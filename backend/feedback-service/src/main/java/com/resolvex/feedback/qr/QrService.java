package com.resolvex.feedback.qr;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.resolvex.feedback.common.ApiException;
import com.resolvex.feedback.form.FeedbackForm;
import com.resolvex.feedback.form.FeedbackFormRepository;
import com.resolvex.feedback.form.FormQuestion;
import com.resolvex.feedback.form.FormStatus;
import com.resolvex.feedback.form.FormVersion;
import com.resolvex.feedback.form.FormVersionRepository;
import com.resolvex.feedback.form.VersionState;
import com.resolvex.feedback.identity.OrgServiceClient;
import com.resolvex.feedback.identity.OrgServiceClient.MyBranch;
import com.resolvex.feedback.qr.QrResponses.Counts;
import com.resolvex.feedback.qr.QrResponses.Filters;
import com.resolvex.feedback.qr.QrResponses.FormOption;
import com.resolvex.feedback.qr.QrResponses.FormOptions;
import com.resolvex.feedback.qr.QrResponses.Option;
import com.resolvex.feedback.qr.QrResponses.PublicQr;
import com.resolvex.feedback.qr.QrResponses.QrDetail;
import com.resolvex.feedback.qr.QrResponses.QrList;
import com.resolvex.feedback.qr.QrResponses.QrView;

import jakarta.persistence.criteria.Predicate;

/**
 * QR codes of one tenant. The tenant always comes from the verified caller, never from the request, and every lookup
 * is limited to it: another company's code answers 404, the same as one that does not exist.
 *
 * <p>
 * Two kinds of caller. A branch manager works with the codes of the branch they run (org-service says which; it is
 * never taken from the request): they generate, list, open and enable or disable those. A tenant administrator sees
 * every code of the company and can enable or disable them, but does not generate them.
 */
@Service
public class QrService {

	static final String NOT_FOUND = "QR code not found";

	static final String NOT_AVAILABLE = "This QR code is not available";

	static final int NAME_MAX = 120;

	private static final int SCAN_WINDOW_DAYS = 30;

	private static final int MAX_PAGE_SIZE = 50;

	private static final List<String> CHIPS = List.of("All", "Enabled", "Disabled");

	private static final SecureRandom RANDOM = new SecureRandom();

	/** The verified caller and the token to pass on to org-service. */
	public record Viewer(UUID tenantId, String role, String subject, String name, String token) {

		boolean isManager() {
			return "BRANCH_MANAGER".equals(this.role);
		}

		boolean isTenantAdmin() {
			return "TENANT_ADMIN".equals(this.role);
		}

	}

	private final QrCodeRepository codes;

	private final QrScanRepository scans;

	private final FeedbackFormRepository forms;

	private final FormVersionRepository versions;

	private final OrgServiceClient orgService;

	private final QrImageRenderer images;

	private final QrProperties properties;

	private final Clock clock;

	public QrService(QrCodeRepository codes, QrScanRepository scans, FeedbackFormRepository forms,
			FormVersionRepository versions, OrgServiceClient orgService, QrImageRenderer images,
			QrProperties properties, Clock clock) {
		this.codes = codes;
		this.scans = scans;
		this.forms = forms;
		this.versions = versions;
		this.orgService = orgService;
		this.images = images;
		this.properties = properties;
		this.clock = clock;
	}

	// ------------------------------------------------------------------------------------------ for admins

	/**
	 * The list. {@code status} is All, Enabled or Disabled (the chips). {@code search} matches the name or the
	 * readable id. A branch manager only ever gets their own branch, whatever {@code branchId} says.
	 */
	@Transactional(readOnly = true)
	public QrList list(Viewer viewer, String search, String branchId, String formId, String status, int page,
			int pageSize) {
		String chip = (status == null || status.isBlank()) ? "All" : status;
		if (!CHIPS.contains(chip)) {
			throw ApiException.badRequest("Validation failed", Map.of("status", "Choose All, Enabled or Disabled"));
		}
		UUID ownBranch = ownBranch(viewer);
		UUID wantedBranch = (ownBranch != null) ? ownBranch : parse(branchId);
		UUID wantedForm = parse(formId);
		int size = Math.min(Math.max(pageSize, 1), MAX_PAGE_SIZE);

		Specification<QrCode> scope = scope(viewer.tenantId(), ownBranch);
		Counts counts = new Counts(this.codes.count(scope), this.codes.count(scope.and(enabled(true))),
				this.codes.count(scope.and(enabled(false))));

		Specification<QrCode> wanted = scope(viewer.tenantId(), wantedBranch);
		if (wantedForm != null) {
			wanted = wanted.and((root, query, cb) -> cb.equal(root.get("formId"), wantedForm));
		}
		if (!"All".equals(chip)) {
			wanted = wanted.and(enabled("Enabled".equals(chip)));
		}
		String needle = (search == null) ? "" : search.strip().toLowerCase(Locale.ROOT);
		if (!needle.isEmpty()) {
			String like = "%" + needle.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
			wanted = wanted.and((root, query, cb) -> cb.or(cb.like(cb.lower(root.get("name")), like, '\\'),
					cb.like(cb.lower(root.get("displayId")), like, '\\')));
		}

		long total = this.codes.count(wanted);
		int pageCount = (int) Math.max(1, Math.ceil(total / (double) size));
		int pageIndex = Math.min(Math.max(page, 1), pageCount) - 1;
		Page<QrCode> found = this.codes.findAll(wanted,
				PageRequest.of(pageIndex, size, Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("displayId"))));
		return new QrList(views(viewer.tenantId(), found.getContent()), total, pageCount, counts);
	}

	/** A QR code with its picture, for the preview. */
	@Transactional(readOnly = true)
	public QrDetail get(Viewer viewer, String id) {
		return detail(viewer.tenantId(), find(viewer, id));
	}

	/**
	 * Generates a QR code for the branch the caller runs, tied to one of the company's published forms. The branch is
	 * never read from the request.
	 */
	@Transactional
	public QrDetail create(Viewer viewer, QrRequests.Create request) {
		if (!viewer.isManager()) {
			throw ApiException.of(403, "Only a branch manager can generate QR codes", Map.of());
		}
		Map<String, String> problems = new LinkedHashMap<>();
		String name = (request == null || request.name() == null) ? "" : request.name().strip();
		if (name.isEmpty()) {
			problems.put("name", "Enter a name for the QR code");
		}
		else if (name.length() > NAME_MAX) {
			problems.put("name", "Use at most " + NAME_MAX + " characters");
		}
		UUID formId = (request == null) ? null : parse(request.formId());
		if (formId == null) {
			problems.put("formId", "Choose a form");
		}
		if (!problems.isEmpty()) {
			throw ApiException.badRequest("Validation failed", problems);
		}

		MyBranch branch = this.orgService.myBranch(viewer.token());
		if (!branch.active()) {
			throw ApiException.of(409, "Your branch is inactive, so it cannot generate QR codes", Map.of());
		}
		UUID branchId = UUID.fromString(branch.id());

		FeedbackForm form = this.forms.findByIdAndTenantId(formId, viewer.tenantId()).orElse(null);
		if (form == null || form.getStatus() != FormStatus.ACTIVE || live(form.getId()).isEmpty()) {
			throw ApiException.badRequest("Validation failed", Map.of("formId", "Choose a published form"));
		}
		if (this.codes.existsByTenantIdAndBranchIdAndNameIgnoreCase(viewer.tenantId(), branchId, name)) {
			throw ApiException.conflict("Your branch already has a QR code with this name", "name");
		}

		Instant now = this.clock.instant();
		QrCode code = new QrCode(UUID.randomUUID(), viewer.tenantId(), nextDisplayId(viewer.tenantId(), branch.name()),
				name, form.getId(), branchId, branch.name(), newPublicCode(), viewer.subject(), viewer.name(),
				"Branch Manager", now);
		try {
			this.codes.saveAndFlush(code);
		}
		catch (DataIntegrityViolationException ex) {
			// Two codes were generated at the same moment, or another code just took this name.
			throw ApiException.of(409, "This QR code could not be saved. Try again.", Map.of());
		}
		return detail(viewer.tenantId(), code);
	}

	/** Enables or disables a code. It is never deleted: its scans and complaints stay. */
	@Transactional
	public QrDetail changeStatus(Viewer viewer, String id, QrRequests.ChangeStatus request) {
		QrCode code = find(viewer, id);
		if (request == null || request.enabled() == null) {
			throw ApiException.badRequest("Validation failed", Map.of("enabled", "Choose enabled or disabled"));
		}
		if (code.isEnabled() != request.enabled()) {
			code.setEnabled(request.enabled(), this.clock.instant());
			this.codes.flush();
		}
		return detail(viewer.tenantId(), code);
	}

	/** The branches and forms that have QR codes the caller can see, for the filters. */
	@Transactional(readOnly = true)
	public Filters filters(Viewer viewer) {
		UUID ownBranch = ownBranch(viewer);
		List<QrCode> visible = (ownBranch == null) ? this.codes.findByTenantId(viewer.tenantId())
				: this.codes.findByTenantIdAndBranchId(viewer.tenantId(), ownBranch);
		Map<UUID, String> branches = new LinkedHashMap<>();
		visible.forEach((code) -> branches.putIfAbsent(code.getBranchId(), code.getBranchName()));
		Map<UUID, FormVersion> current = currentVersions(viewer.tenantId(),
				visible.stream().map(QrCode::getFormId).collect(Collectors.toSet()));
		Map<UUID, String> formNames = new LinkedHashMap<>();
		visible.forEach((code) -> {
			FormVersion version = current.get(code.getFormId());
			formNames.putIfAbsent(code.getFormId(), (version == null) ? "Form" : version.getName());
		});
		return new Filters(options(branches), options(formNames));
	}

	/** The forms a QR code can be generated for: active forms with a live version. */
	@Transactional(readOnly = true)
	public FormOptions formOptions(UUID tenantId) {
		List<FeedbackForm> active = this.forms.findByTenantId(tenantId)
			.stream()
			.filter((form) -> form.getStatus() == FormStatus.ACTIVE)
			.toList();
		Map<UUID, FormVersion> live = this.versions
			.findByTenantIdAndFormIdInAndStateIn(tenantId, active.stream().map(FeedbackForm::getId).toList(),
					EnumSet.of(VersionState.PUBLISHED))
			.stream()
			.collect(Collectors.toMap(FormVersion::getFormId, (version) -> version));
		List<FormOption> items = active.stream()
			.filter((form) -> live.containsKey(form.getId()))
			.map((form) -> new FormOption(form.getId().toString(), live.get(form.getId()).getName(),
					"v" + live.get(form.getId()).getNumber()))
			.sorted((a, b) -> a.name().compareToIgnoreCase(b.name()))
			.toList();
		return new FormOptions(items);
	}

	/** The picture of a code, as a PNG or an SVG, for printing or saving. */
	@Transactional(readOnly = true)
	public Image image(Viewer viewer, String id, String format, int size) {
		QrCode code = find(viewer, id);
		String url = this.properties.scanUrl(code.getPublicCode());
		if ("svg".equalsIgnoreCase(format)) {
			return new Image(this.images.svg(url).getBytes(java.nio.charset.StandardCharsets.UTF_8), "image/svg+xml",
					code.getDisplayId() + ".svg");
		}
		if (format != null && !format.isBlank() && !"png".equalsIgnoreCase(format)) {
			throw ApiException.badRequest("Validation failed", Map.of("format", "Choose png or svg"));
		}
		return new Image(this.images.png(url, Math.min(Math.max(size, 128), 2048)), "image/png",
				code.getDisplayId() + ".png");
	}

	/** A QR picture ready to send. */
	public record Image(byte[] bytes, String contentType, String filename) {
	}

	// ----------------------------------------------------------------------------------------- for customers

	/**
	 * What a customer's phone gets when it opens a code. No sign-in and no tenant check (the public code in the link
	 * is the permission), so a code that is unknown, disabled, or tied to a form that is inactive or unpublished all
	 * answer the same 404. A successful open is counted as a scan.
	 */
	@Transactional
	public PublicQr resolve(String publicCode) {
		Open open = open(publicCode);
		QrCode code = open.code();
		this.scans.save(new QrScan(UUID.randomUUID(), code.getId(), code.getTenantId(), this.clock.instant()));
		return new PublicQr(code.getDisplayId(), code.getBranchName(), open.form().getId().toString(),
				open.live().getId().toString(), open.live().getNumber(), open.live().getName(),
				open.live().getQuestions());
	}

	/**
	 * What a customer's submission needs to know about the code it was scanned from: the company and branch it
	 * belongs to and the live version of its form (the questions the answers are checked against). The same 404 as
	 * {@link #resolve} for a code that cannot be used. Opening for a submission is not counted as a scan.
	 */
	@Transactional(readOnly = true)
	public SubmitTarget submitTarget(String publicCode) {
		Open open = open(publicCode);
		return new SubmitTarget(open.code().getId(), open.code().getTenantId(), open.code().getBranchId(),
				open.live().getId(), open.live().getQuestions());
	}

	/** Where a submission goes: the QR code, its company and branch, and the live form version. */
	public record SubmitTarget(UUID qrCodeId, UUID tenantId, UUID branchId, UUID liveVersionId,
			List<FormQuestion> questions) {
	}

	private record Open(QrCode code, FeedbackForm form, FormVersion live) {
	}

	/** An enabled code whose form is active and has a live version, or the one 404 every other case gets. */
	private Open open(String publicCode) {
		QrCode code = (publicCode == null || publicCode.isBlank()) ? null
				: this.codes.findByPublicCode(publicCode.strip()).orElse(null);
		if (code == null || !code.isEnabled()) {
			throw ApiException.notFound(NOT_AVAILABLE);
		}
		FeedbackForm form = this.forms.findByIdAndTenantId(code.getFormId(), code.getTenantId()).orElse(null);
		if (form == null || form.getStatus() != FormStatus.ACTIVE) {
			throw ApiException.notFound(NOT_AVAILABLE);
		}
		FormVersion live = live(form.getId()).orElseThrow(() -> ApiException.notFound(NOT_AVAILABLE));
		return new Open(code, form, live);
	}

	// ----------------------------------------------------------------------------------------------- helpers

	/** The branch a branch manager runs (asked from org-service), or null for a tenant administrator. */
	private UUID ownBranch(Viewer viewer) {
		if (viewer.isManager()) {
			return UUID.fromString(this.orgService.myBranch(viewer.token()).id());
		}
		if (viewer.isTenantAdmin()) {
			return null;
		}
		throw ApiException.of(403, "You do not have access to QR codes", Map.of());
	}

	private QrCode find(Viewer viewer, String id) {
		UUID ownBranch = ownBranch(viewer);
		UUID codeId = parse(id);
		if (codeId == null) {
			throw ApiException.notFound(NOT_FOUND);
		}
		QrCode code = this.codes.findByIdAndTenantId(codeId, viewer.tenantId())
			.orElseThrow(() -> ApiException.notFound(NOT_FOUND));
		if (ownBranch != null && !ownBranch.equals(code.getBranchId())) {
			// Another branch's code looks the same as one that does not exist.
			throw ApiException.notFound(NOT_FOUND);
		}
		return code;
	}

	private static Specification<QrCode> scope(UUID tenantId, UUID branchId) {
		return (root, query, cb) -> {
			Predicate inTenant = cb.equal(root.get("tenantId"), tenantId);
			return (branchId == null) ? inTenant : cb.and(inTenant, cb.equal(root.get("branchId"), branchId));
		};
	}

	private static Specification<QrCode> enabled(boolean value) {
		return (root, query, cb) -> cb.equal(root.get("enabled"), value);
	}

	private Optional<FormVersion> live(UUID formId) {
		return this.versions.findByFormIdAndState(formId, VersionState.PUBLISHED);
	}

	/** Each form's live version, or its newest one when none is live. */
	private Map<UUID, FormVersion> currentVersions(UUID tenantId, Collection<UUID> formIds) {
		if (formIds.isEmpty()) {
			return Map.of();
		}
		Map<UUID, FormVersion> result = new HashMap<>();
		for (FormVersion version : this.versions.findByTenantIdAndFormIdInAndStateIn(tenantId, formIds,
				EnumSet.allOf(VersionState.class))) {
			FormVersion kept = result.get(version.getFormId());
			if (kept == null || rank(version) > rank(kept)) {
				result.put(version.getFormId(), version);
			}
		}
		return result;
	}

	/** A live version wins over a draft or a retired one; otherwise the higher number wins. */
	private static int rank(FormVersion version) {
		return (version.getState() == VersionState.PUBLISHED ? 1_000_000 : 0) + version.getNumber();
	}

	private List<QrView> views(UUID tenantId, List<QrCode> page) {
		if (page.isEmpty()) {
			return List.of();
		}
		Map<UUID, FormVersion> current = currentVersions(tenantId,
				page.stream().map(QrCode::getFormId).collect(Collectors.toSet()));
		Instant since = this.clock.instant().minus(Duration.ofDays(SCAN_WINDOW_DAYS));
		Map<UUID, Long> scanCounts = new HashMap<>();
		for (Object[] pair : this.scans.countSince(tenantId, page.stream().map(QrCode::getId).toList(), since)) {
			scanCounts.put((UUID) pair[0], (Long) pair[1]);
		}
		List<QrView> views = new ArrayList<>();
		for (QrCode code : page) {
			views.add(view(code, current.get(code.getFormId()), scanCounts.getOrDefault(code.getId(), 0L)));
		}
		return views;
	}

	private static QrView view(QrCode code, FormVersion form, long scans) {
		return new QrView(code.getId().toString(), code.getDisplayId(), code.getName(), code.getBranchId().toString(),
				code.getBranchName(), code.getFormId().toString(), (form == null) ? "Form" : form.getName(),
				(form == null) ? "" : "v" + form.getNumber(), code.getCreatedByName(), code.getCreatedByRole(),
				code.getCreatedAt(), code.isEnabled(), scans);
	}

	private QrDetail detail(UUID tenantId, QrCode code) {
		List<QrView> row = views(tenantId, List.of(code));
		String url = this.properties.scanUrl(code.getPublicCode());
		return new QrDetail(row.get(0), url, this.images.svg(url));
	}

	private String nextDisplayId(UUID tenantId, String branchName) {
		String letters = branchName.toUpperCase(Locale.ROOT).replaceAll("[^A-Z]", "");
		String prefix = (letters + "XXX").substring(0, 3);
		int next = (int) this.codes.countByTenantIdAndDisplayIdStartingWith(tenantId, "QR-" + prefix + "-") + 1;
		String id;
		do {
			id = String.format(Locale.ROOT, "QR-%s-%04d", prefix, next++);
		}
		while (this.codes.existsByTenantIdAndDisplayId(tenantId, id));
		return id;
	}

	/** 128 random bits: nobody can guess another code's link. */
	private static String newPublicCode() {
		byte[] bytes = new byte[16];
		RANDOM.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	private static List<Option> options(Map<UUID, String> byId) {
		return byId.entrySet()
			.stream()
			.map((entry) -> new Option(entry.getKey().toString(), entry.getValue()))
			.sorted((a, b) -> a.name().compareToIgnoreCase(b.name()))
			.toList();
	}

	private static UUID parse(String id) {
		try {
			return (id == null || id.isBlank()) ? null : UUID.fromString(id.strip());
		}
		catch (IllegalArgumentException ex) {
			return null;
		}
	}

}
