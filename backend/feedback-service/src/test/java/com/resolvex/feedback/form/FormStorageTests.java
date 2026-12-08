package com.resolvex.feedback.form;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;

/** Forms and versions against the real PostgreSQL schema from the Flyway migration. Each test rolls back. */
@SpringBootTest
@Transactional
class FormStorageTests {

	private static final UUID TENANT = UUID.randomUUID();

	private static final UUID OTHER_TENANT = UUID.randomUUID();

	private static final List<FormQuestion> QUESTIONS = List.of(
			new FormQuestion("q1", "rating", "How was your visit today?", true, true, List.of()),
			new FormQuestion("q2", "tiles", "Which area was the problem?", true, true, List.of("Food", "Service")),
			new FormQuestion("q3", "section", "", false, false, List.of()));

	@Autowired
	private FeedbackFormRepository forms;

	@Autowired
	private FormVersionRepository versions;

	@Autowired
	private EntityManager entityManager;

	@Autowired
	private JdbcTemplate jdbc;

	private FeedbackForm newForm(UUID tenant) {
		return this.forms.saveAndFlush(new FeedbackForm(UUID.randomUUID(), tenant, Instant.now()));
	}

	private FormVersion newDraft(FeedbackForm form, int number) {
		return this.versions.saveAndFlush(
				FormVersion.draft(form.getId(), form.getTenantId(), number, "Guest feedback", QUESTIONS, Instant.now()));
	}

	@Test
	void questionsAreStoredAsJsonAndReadBackUnchanged() {
		FeedbackForm form = newForm(TENANT);
		FormVersion draft = newDraft(form, 1);
		this.entityManager.clear();

		FormVersion read = this.versions.findById(draft.getId()).orElseThrow();
		assertEquals(QUESTIONS, read.getQuestions());
		assertEquals(VersionState.DRAFT, read.getState());
		assertEquals("Guest feedback", read.getName());

		String type = this.jdbc.queryForObject("SELECT questions -> 1 ->> 'type' FROM form_versions WHERE id = ?",
				String.class, draft.getId());
		assertEquals("tiles", type);
		String options = this.jdbc.queryForObject("SELECT questions -> 1 -> 'options' ->> 1 FROM form_versions WHERE id = ?",
				String.class, draft.getId());
		assertEquals("Service", options);
	}

	@Test
	void aNewFormIsActive() {
		FeedbackForm form = newForm(TENANT);
		this.entityManager.clear();
		assertEquals(FormStatus.ACTIVE, this.forms.findById(form.getId()).orElseThrow().getStatus());
	}

	@Test
	void anotherTenantsFormIsNotFound() {
		FeedbackForm form = newForm(TENANT);
		assertTrue(this.forms.findByIdAndTenantId(form.getId(), TENANT).isPresent());
		assertTrue(this.forms.findByIdAndTenantId(form.getId(), OTHER_TENANT).isEmpty());
	}

	@Test
	void publishingAndRetiringMoveThroughTheStates() {
		FeedbackForm form = newForm(TENANT);
		FormVersion v1 = newDraft(form, 1);
		v1.publish(Instant.now());
		this.versions.saveAndFlush(v1);

		FormVersion v2 = newDraft(form, 2);
		v1.retire(Instant.now());
		this.versions.saveAndFlush(v1);
		v2.publish(Instant.now());
		this.versions.saveAndFlush(v2);
		this.entityManager.clear();

		assertEquals(2, this.versions.findByFormIdAndState(form.getId(), VersionState.PUBLISHED).orElseThrow().getNumber());
		assertTrue(this.versions.findByFormIdAndState(form.getId(), VersionState.DRAFT).isEmpty());
		FormVersion retired = this.versions.findById(v1.getId()).orElseThrow();
		assertEquals(VersionState.RETIRED, retired.getState());
		assertTrue(retired.getPublishedAt() != null && retired.getRetiredAt() != null);
		assertEquals(2, this.versions.findFirstByFormIdOrderByNumberDesc(form.getId()).orElseThrow().getNumber());
	}

	@Test
	void aPublishedVersionCannotBeEditedOrPublishedAgain() {
		FeedbackForm form = newForm(TENANT);
		FormVersion v1 = newDraft(form, 1);
		v1.publish(Instant.now());
		assertThrows(IllegalStateException.class, () -> v1.replaceContent("New name", List.of(), Instant.now()));
		assertThrows(IllegalStateException.class, () -> v1.publish(Instant.now()));
	}

	@Test
	void aDraftCanBeReplaced() {
		FeedbackForm form = newForm(TENANT);
		FormVersion draft = newDraft(form, 1);
		List<FormQuestion> changed = List.of(new FormQuestion("q9", "text", "Anything else?", false, false, null));
		draft.replaceContent("Renamed", changed, Instant.now());
		this.versions.saveAndFlush(draft);
		this.entityManager.clear();

		FormVersion read = this.versions.findById(draft.getId()).orElseThrow();
		assertEquals("Renamed", read.getName());
		assertEquals(changed, read.getQuestions());
	}

	@Test
	void theDatabaseAllowsOnlyOneDraftPerForm() {
		FeedbackForm form = newForm(TENANT);
		newDraft(form, 1);
		assertThrows(DataIntegrityViolationException.class, () -> newDraft(form, 2));
	}

	@Test
	void theDatabaseAllowsOnlyOneLiveVersionPerForm() {
		FeedbackForm form = newForm(TENANT);
		UUID formId = form.getId();
		this.jdbc.update("INSERT INTO form_versions (id, form_id, tenant_id, number, state, name, published_at)"
				+ " VALUES (?, ?, ?, 1, 'PUBLISHED', 'A', now())", UUID.randomUUID(), formId, TENANT);
		assertThrows(DataIntegrityViolationException.class,
				() -> this.jdbc.update("INSERT INTO form_versions (id, form_id, tenant_id, number, state, name, published_at)"
						+ " VALUES (?, ?, ?, 2, 'PUBLISHED', 'B', now())", UUID.randomUUID(), formId, TENANT));
	}

	@Test
	void versionNumbersAreUniquePerForm() {
		FeedbackForm form = newForm(TENANT);
		FormVersion v1 = newDraft(form, 1);
		v1.publish(Instant.now());
		this.versions.saveAndFlush(v1);
		assertThrows(DataIntegrityViolationException.class, () -> newDraft(form, 1));
	}

}
