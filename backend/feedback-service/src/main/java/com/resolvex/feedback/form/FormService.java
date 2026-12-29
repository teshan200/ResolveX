package com.resolvex.feedback.form;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.resolvex.feedback.common.ApiException;
import com.resolvex.feedback.form.FormResponses.Counts;
import com.resolvex.feedback.form.FormResponses.FormDetail;
import com.resolvex.feedback.form.FormResponses.FormList;
import com.resolvex.feedback.form.FormResponses.FormRow;
import com.resolvex.feedback.form.FormResponses.PublicForm;
import com.resolvex.feedback.form.FormResponses.VersionView;

/**
 * Feedback forms of one tenant. The tenant always comes from the verified caller, never from the request, and every
 * lookup is limited to it: another company's form answers 404, the same as one that does not exist.
 */
@Service
public class FormService {

	static final String NOT_FOUND = "Form not found";

	static final String NOT_AVAILABLE = "This form is not available";

	static final String DEFAULT_NAME = "Untitled form";

	static final String NO_DRAFT = "There are no unpublished changes to publish.";

	static final String CHANGED_ELSEWHERE = "This form was changed somewhere else. Reload it and try again.";

	static final String PUBLISHED = "Published";

	static final String DRAFT = "Draft";

	static final String INACTIVE = "Inactive";

	private static final List<String> STATUSES = List.of("All", PUBLISHED, DRAFT, INACTIVE);

	private static final List<String> SORT_KEYS = List.of("name", "status", "responses", "completion", "updated");

	private static final Map<String, Integer> STATUS_RANK = Map.of(PUBLISHED, 3, DRAFT, 2, INACTIVE, 1);

	private final FeedbackFormRepository forms;

	private final FormVersionRepository versions;

	private final Clock clock;

	public FormService(FeedbackFormRepository forms, FormVersionRepository versions, Clock clock) {
		this.forms = forms;
		this.versions = versions;
		this.clock = clock;
	}

	/**
	 * The forms list. {@code status} is All, Published, Draft or Inactive (the chips). {@code search} matches the
	 * name. {@code sort} is name, status, responses, completion or updated; without one the newest rows come first.
	 */
	@Transactional(readOnly = true)
	public FormList list(UUID tenantId, String status, String search, String sort, String direction) {
		String chip = (status == null || status.isBlank()) ? "All" : status;
		if (!STATUSES.contains(chip)) {
			throw ApiException.badRequest("Validation failed", Map.of("status", "Choose All, Published, Draft or Inactive"));
		}
		if (sort != null && !sort.isBlank() && !SORT_KEYS.contains(sort)) {
			throw ApiException.badRequest("Validation failed", Map.of("sort", "Unknown sort"));
		}

		List<FormRow> all = rows(tenantId);
		Counts counts = new Counts(all.size(), count(all, PUBLISHED), count(all, DRAFT), count(all, INACTIVE));

		String query = (search == null) ? "" : search.strip().toLowerCase(Locale.ROOT);
		List<FormRow> matched = all.stream()
			.filter((row) -> "All".equals(chip) || row.status().equals(chip))
			.filter((row) -> query.isEmpty() || row.name().toLowerCase(Locale.ROOT).contains(query))
			.sorted(order(sort, direction))
			.toList();
		return new FormList(matched, matched.size(), counts);
	}

	/** Opens a form in the builder. */
	@Transactional(readOnly = true)
	public FormDetail get(UUID tenantId, String id) {
		return detail(find(tenantId, id));
	}

	/** Every version of a form, newest first: the draft, the live one and the retired ones. */
	@Transactional(readOnly = true)
	public List<VersionView> history(UUID tenantId, String id) {
		FeedbackForm form = find(tenantId, id);
		return this.versions.findByFormIdOrderByNumberDesc(form.getId()).stream().map(FormService::view).toList();
	}

	/** A new form: active, with Draft v1. The feedback question is added if the request has none. */
	@Transactional
	public FormDetail create(UUID tenantId, FormRequests.Create request) {
		String name = (request == null || request.name() == null) ? DEFAULT_NAME : request.name().strip();
		List<FormQuestion> questions = (request == null || request.questions() == null) ? List.of()
				: request.questions();
		if (questions.stream().noneMatch(QuestionRules::isFeedback)) {
			questions = new ArrayList<>(questions);
			questions.add(new FormQuestion("feedback", QuestionType.FEEDBACK.wire(), "Your feedback", true, List.of()));
		}
		QuestionRules.checkDraft(name, questions);
		QuestionRules.checkFeedback(questions);

		Instant now = this.clock.instant();
		FeedbackForm form = this.forms.save(new FeedbackForm(UUID.randomUUID(), tenantId, now));
		this.versions.save(FormVersion.draft(form.getId(), tenantId, 1, name, questions, now));
		this.forms.flush();
		return detail(form);
	}

	/**
	 * Autosave: replaces the draft's name and questions. A form whose only version is live gets a new draft (the next
	 * version number) holding the given content, so the live version never changes.
	 */
	@Transactional
	public FormDetail saveDraft(UUID tenantId, String id, FormRequests.SaveDraft request) {
		FeedbackForm form = find(tenantId, id);
		String name = (request == null || request.name() == null) ? null : request.name().strip();
		List<FormQuestion> questions = (request == null) ? null : request.questions();
		QuestionRules.checkDraft(name, questions);
		QuestionRules.checkFeedback(questions);

		Instant now = this.clock.instant();
		Optional<FormVersion> draft = this.versions.findByFormIdAndState(form.getId(), VersionState.DRAFT);
		if (draft.isPresent()) {
			draft.get().replaceContent(name, questions, now);
		}
		else {
			int next = this.versions.findFirstByFormIdOrderByNumberDesc(form.getId())
				.map((latest) -> latest.getNumber() + 1)
				.orElse(1);
			this.versions.save(FormVersion.draft(form.getId(), tenantId, next, name, questions, now));
		}
		form.touch(now);
		flush();
		return detail(form);
	}

	/**
	 * Publishes the draft: it becomes the live version and the previous live version is retired. Everything a
	 * customer will see must be complete ({@link QuestionRules#checkPublishable}).
	 */
	@Transactional
	public FormDetail publish(UUID tenantId, String id) {
		FeedbackForm form = find(tenantId, id);
		FormVersion draft = this.versions.findByFormIdAndState(form.getId(), VersionState.DRAFT)
			.orElseThrow(() -> ApiException.of(409, NO_DRAFT, Map.of()));
		QuestionRules.checkPublishable(draft.getName(), draft.getQuestions());
		QuestionRules.checkFeedback(draft.getQuestions());

		Instant now = this.clock.instant();
		Optional<FormVersion> live = this.versions.findByFormIdAndState(form.getId(), VersionState.PUBLISHED);
		if (live.isPresent()) {
			live.get().retire(now);
			// Written before the draft goes live: the database allows only one live version per form at a time.
			flush();
		}
		draft.publish(now);
		form.touch(now);
		flush();
		return detail(form);
	}

	/**
	 * Activates or deactivates a form. An inactive form keeps all its versions and can still be edited, but customers
	 * can no longer open it. Setting the status it already has changes nothing.
	 */
	@Transactional
	public FormDetail changeStatus(UUID tenantId, String id, FormRequests.ChangeStatus request) {
		FeedbackForm form = find(tenantId, id);
		if (request == null || request.active() == null) {
			throw ApiException.badRequest("Validation failed", Map.of("active", "Choose active or inactive"));
		}
		FormStatus wanted = request.active() ? FormStatus.ACTIVE : FormStatus.INACTIVE;
		if (form.getStatus() != wanted) {
			form.changeStatus(wanted, this.clock.instant());
			this.forms.flush();
		}
		return detail(form);
	}

	/**
	 * The live version of a form, for the customer's form page. No tenant check (the form id is in the QR link), so a
	 * form that is inactive, never published or unknown all answer the same 404.
	 */
	@Transactional(readOnly = true)
	public PublicForm publicForm(String id) {
		UUID formId = parse(id);
		FeedbackForm form = (formId == null) ? null : this.forms.findById(formId).orElse(null);
		if (form == null || form.getStatus() != FormStatus.ACTIVE) {
			throw ApiException.notFound(NOT_AVAILABLE);
		}
		FormVersion live = this.versions.findByFormIdAndState(form.getId(), VersionState.PUBLISHED)
			.orElseThrow(() -> ApiException.notFound(NOT_AVAILABLE));
		return new PublicForm(form.getId().toString(), live.getId().toString(), live.getNumber(), live.getName(),
				live.getQuestions());
	}

	private void flush() {
		try {
			this.versions.flush();
		}
		catch (DataIntegrityViolationException ex) {
			// Someone else saved or published this form at the same moment (two tabs, two admins).
			throw ApiException.of(409, CHANGED_ELSEWHERE, Map.of());
		}
	}

	FeedbackForm find(UUID tenantId, String id) {
		UUID formId = parse(id);
		if (formId == null) {
			throw ApiException.notFound(NOT_FOUND);
		}
		return this.forms.findByIdAndTenantId(formId, tenantId).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
	}

	FormDetail detail(FeedbackForm form) {
		Optional<FormVersion> draft = this.versions.findByFormIdAndState(form.getId(), VersionState.DRAFT);
		Optional<FormVersion> live = this.versions.findByFormIdAndState(form.getId(), VersionState.PUBLISHED);
		String status = (form.getStatus() == FormStatus.INACTIVE) ? INACTIVE : live.isPresent() ? PUBLISHED : DRAFT;
		return new FormDetail(form.getId().toString(), status, form.getStatus() == FormStatus.ACTIVE,
				draft.map(FormService::view).orElse(null), live.map(FormService::view).orElse(null),
				form.getCreatedAt(), form.getUpdatedAt());
	}

	private List<FormRow> rows(UUID tenantId) {
		List<FeedbackForm> tenantForms = this.forms.findByTenantId(tenantId);
		if (tenantForms.isEmpty()) {
			return List.of();
		}
		Map<UUID, List<FormVersion>> byForm = this.versions
			.findByTenantIdAndFormIdInAndStateIn(tenantId, tenantForms.stream().map(FeedbackForm::getId).toList(),
					EnumSet.allOf(VersionState.class))
			.stream()
			.collect(Collectors.groupingBy(FormVersion::getFormId));

		List<FormRow> rows = new ArrayList<>();
		for (FeedbackForm form : tenantForms) {
			List<FormVersion> formVersions = byForm.getOrDefault(form.getId(), List.of());
			Map<VersionState, FormVersion> current = formVersions.stream()
				.filter((version) -> version.getState() != VersionState.RETIRED)
				.collect(Collectors.toMap(FormVersion::getState, Function.identity()));
			FormVersion live = current.get(VersionState.PUBLISHED);
			FormVersion draft = current.get(VersionState.DRAFT);

			if (form.getStatus() == FormStatus.INACTIVE) {
				// One row for an inactive form: its newest version that went live, or its draft if none ever did.
				formVersions.stream()
					.filter((version) -> !version.isDraft())
					.max(Comparator.comparingInt(FormVersion::getNumber))
					.or(() -> Optional.ofNullable(draft))
					.ifPresent((version) -> rows.add(row(form, version, INACTIVE, label(version, false))));
				continue;
			}
			if (live != null) {
				rows.add(row(form, live, PUBLISHED, label(live, false)));
			}
			if (draft != null) {
				// "v5 draft" next to a live v4; a form that was never published just shows "v1".
				rows.add(row(form, draft, DRAFT, label(draft, live != null)));
			}
		}
		return rows;
	}

	private static FormRow row(FeedbackForm form, FormVersion version, String status, String label) {
		return new FormRow(version.getId().toString(), form.getId().toString(), version.getName(), null, label, status,
				null, null, version.getUpdatedAt());
	}

	private static String label(FormVersion version, boolean draftNextToLive) {
		return "v" + version.getNumber() + (draftNextToLive ? " draft" : "");
	}

	private static long count(List<FormRow> rows, String status) {
		return rows.stream().filter((row) -> row.status().equals(status)).count();
	}

	private static Comparator<FormRow> order(String sort, String direction) {
		Comparator<FormRow> newestFirst = Comparator.comparing(FormRow::updatedAt).reversed();
		if (sort == null || sort.isBlank()) {
			return newestFirst;
		}
		Comparator<FormRow> by = switch (sort) {
			case "name" -> Comparator.comparing((FormRow row) -> row.name().toLowerCase(Locale.ROOT));
			case "status" -> Comparator.comparing((FormRow row) -> STATUS_RANK.get(row.status()));
			// No submissions exist yet, so every form has no responses and no completion rate.
			case "responses", "completion" -> (a, b) -> 0;
			default -> Comparator.comparing(FormRow::updatedAt);
		};
		if ("desc".equalsIgnoreCase(direction)) {
			by = by.reversed();
		}
		return by.thenComparing(newestFirst);
	}

	static VersionView view(FormVersion version) {
		String state = switch (version.getState()) {
			case DRAFT -> DRAFT;
			case PUBLISHED -> PUBLISHED;
			case RETIRED -> "Retired";
		};
		return new VersionView(version.getId().toString(), version.getNumber(), state, version.getName(),
				version.getQuestions(), version.getUpdatedAt(), version.getPublishedAt());
	}

	private static UUID parse(String id) {
		try {
			return UUID.fromString(id);
		}
		catch (IllegalArgumentException | NullPointerException ex) {
			return null;
		}
	}

}
