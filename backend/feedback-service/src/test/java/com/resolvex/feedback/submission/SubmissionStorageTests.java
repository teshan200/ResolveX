package com.resolvex.feedback.submission;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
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

/**
 * Submissions, answers and files against the real PostgreSQL schema from the Flyway migrations. Each test rolls back.
 * Statements that the database must refuse are sent with plain SQL inside a savepoint, because after a refused
 * statement PostgreSQL would otherwise reject everything else in the same transaction.
 */
@SpringBootTest
@Transactional
class SubmissionStorageTests {

	private static final UUID TENANT = UUID.randomUUID();

	private static final UUID OTHER_TENANT = UUID.randomUUID();

	private static final UUID BRANCH = UUID.randomUUID();

	@Autowired
	private SubmissionRepository submissions;

	@Autowired
	private SubmissionAnswerRepository answers;

	@Autowired
	private SubmissionFileRepository files;

	@Autowired
	private EntityManager entityManager;

	@Autowired
	private JdbcTemplate jdbc;

	/** A QR code row (with the form and published version it needs) for the given company. */
	private record Setup(UUID qrCodeId, UUID versionId) {
	}

	private Setup newQrCode(UUID tenant) {
		UUID formId = UUID.randomUUID();
		UUID versionId = UUID.randomUUID();
		UUID qrId = UUID.randomUUID();
		this.jdbc.update("INSERT INTO forms (id, tenant_id, status) VALUES (?, ?, 'ACTIVE')", formId, tenant);
		this.jdbc.update("INSERT INTO form_versions (id, form_id, tenant_id, number, state, name, published_at)"
				+ " VALUES (?, ?, ?, 1, 'PUBLISHED', 'Guest feedback', now())", versionId, formId, tenant);
		this.jdbc.update("INSERT INTO qr_codes (id, tenant_id, display_id, name, form_id, branch_id, branch_name,"
				+ " public_code, created_by_subject, created_by_name, created_by_role)"
				+ " VALUES (?, ?, ?, ?, ?, ?, 'Colombo', ?, 'sub', 'Manager', 'BRANCH_MANAGER')", qrId, tenant,
				"QR-" + UUID.randomUUID().toString().substring(0, 8), "Door " + qrId, formId, BRANCH,
				UUID.randomUUID().toString());
		return new Setup(qrId, versionId);
	}

	private Submission save(UUID tenant, Setup setup, String trackingCode, String idempotencyKey) {
		return this.submissions.saveAndFlush(new Submission(UUID.randomUUID(), tenant, setup.qrCodeId(),
				setup.versionId(), BRANCH, trackingCode, idempotencyKey, Instant.now()));
	}

	/** The same insert with plain SQL, for the cases the database has to refuse. */
	private void insertSubmission(UUID tenant, Setup setup, String trackingCode, String idempotencyKey) {
		this.jdbc.update("INSERT INTO submissions (id, tenant_id, qr_code_id, form_version_id, branch_id, tracking_code,"
				+ " idempotency_key) VALUES (?, ?, ?, ?, ?, ?, ?)", UUID.randomUUID(), tenant, setup.qrCodeId(),
				setup.versionId(), BRANCH, trackingCode, idempotencyKey);
	}

	private void insertAnswer(UUID submissionId, UUID tenant, String questionId, String json) {
		this.jdbc.update("INSERT INTO submission_answers (id, submission_id, tenant_id, question_id, question_type,"
				+ " value) VALUES (?, ?, ?, ?, 'rating', ?::jsonb)", UUID.randomUUID(), submissionId, tenant, questionId,
				json);
	}

	private void insertFile(UUID submissionId, UUID tenant, String questionId, String key, long size) {
		this.jdbc.update("INSERT INTO submission_files (id, submission_id, tenant_id, question_id, storage_key,"
				+ " content_type, size_bytes) VALUES (?, ?, ?, ?, ?, 'image/jpeg', ?)", UUID.randomUUID(), submissionId,
				tenant, questionId, key, size);
	}

	/** Runs a statement that must be refused, then goes back to the savepoint so the test can carry on. */
	private void assertRefused(String message, Runnable statement) {
		this.jdbc.execute("SAVEPOINT before_refused");
		assertThrows(DataIntegrityViolationException.class, statement::run, message);
		this.jdbc.execute("ROLLBACK TO SAVEPOINT before_refused");
	}

	@Test
	void aSubmissionIsSavedWithItsAnswersAndPhotoAndReadBack() {
		Setup setup = newQrCode(TENANT);
		Submission saved = save(TENANT, setup, "RX-7K4M9Q2X", "key-1");
		this.answers.save(new SubmissionAnswer(UUID.randomUUID(), saved.getId(), TENANT, "q1", "rating", "4"));
		this.answers.save(new SubmissionAnswer(UUID.randomUUID(), saved.getId(), TENANT, "q2", "tiles",
				"[\"Food\",\"Service\"]"));
		this.answers.save(new SubmissionAnswer(UUID.randomUUID(), saved.getId(), TENANT, "q3", "text",
				"\"The soup was cold\""));
		this.files.saveAndFlush(new SubmissionFile(UUID.randomUUID(), saved.getId(), TENANT, "q4",
				"tenant/t/submissions/s/a1b2c3.jpg", "image/jpeg", 20480, Instant.now()));
		this.entityManager.clear();

		Submission read = this.submissions.findByTrackingCode("RX-7K4M9Q2X").orElseThrow();
		assertEquals(saved.getId(), read.getId());
		assertEquals(BRANCH, read.getBranchId());
		assertEquals(setup.versionId(), read.getFormVersionId());
		assertNull(read.getCaseId());
		assertEquals(3, this.answers.findBySubmissionIdAndTenantId(read.getId(), TENANT).size());
		List<SubmissionFile> photos = this.files.findBySubmissionIdAndTenantId(read.getId(), TENANT);
		assertEquals(1, photos.size());
		assertEquals("image/jpeg", photos.get(0).getContentType());

		// The answers really are JSON in the database, not quoted text.
		assertEquals("number", this.jdbc.queryForObject(
				"SELECT jsonb_typeof(value) FROM submission_answers WHERE submission_id = ? AND question_id = 'q1'",
				String.class, read.getId()));
		assertEquals("array", this.jdbc.queryForObject(
				"SELECT jsonb_typeof(value) FROM submission_answers WHERE submission_id = ? AND question_id = 'q2'",
				String.class, read.getId()));
		assertEquals("Service", this.jdbc.queryForObject(
				"SELECT value ->> 1 FROM submission_answers WHERE submission_id = ? AND question_id = 'q2'",
				String.class, read.getId()));
		assertEquals("The soup was cold", this.jdbc.queryForObject(
				"SELECT value #>> '{}' FROM submission_answers WHERE submission_id = ? AND question_id = 'q3'",
				String.class, read.getId()));
	}

	@Test
	void aTrackingCodeIsUniqueAcrossAllCompanies() {
		save(TENANT, newQrCode(TENANT), "RX-AAAA2222", "key-1");
		Setup other = newQrCode(OTHER_TENANT);
		assertRefused("same code, other company", () -> insertSubmission(OTHER_TENANT, other, "RX-AAAA2222", "key-9"));
	}

	@Test
	void aTrackingCodeMustHaveTheAgreedFormat() {
		Setup setup = newQrCode(TENANT);
		for (String bad : List.of("RX-1042", "rx-7k4m9q2x", "RX-7K4M9Q2", "RX-7K4M9Q2XX", "RX-0OI11111", "7K4M9Q2X")) {
			assertRefused(bad, () -> insertSubmission(TENANT, setup, bad, "key-" + bad));
		}
		insertSubmission(TENANT, setup, "RX-ABCDEFGH", "key-ok");
	}

	@Test
	void theSameKeyOnTheSameQrCodeIsRejectedButAnotherCodeMayReuseIt() {
		Setup setup = newQrCode(TENANT);
		Submission first = save(TENANT, setup, "RX-BBBB3333", "same-key");
		assertRefused("same key, same code", () -> insertSubmission(TENANT, setup, "RX-CCCC4444", "same-key"));
		this.entityManager.clear();

		assertEquals(first.getId(),
				this.submissions.findByQrCodeIdAndIdempotencyKey(setup.qrCodeId(), "same-key").orElseThrow().getId());
		save(TENANT, newQrCode(TENANT), "RX-DDDD5555", "same-key");
	}

	@Test
	void aSubmissionCannotPointAtAnotherCompanysQrCodeOrVersion() {
		Setup other = newQrCode(OTHER_TENANT);
		assertRefused("other company's code", () -> insertSubmission(TENANT, other, "RX-EEEE6666", "key-1"));
	}

	@Test
	void oneQuestionHasOnlyOneAnswer() {
		Submission saved = save(TENANT, newQrCode(TENANT), "RX-FFFF7777", "key-1");
		insertAnswer(saved.getId(), TENANT, "q1", "5");
		assertRefused("second answer to q1", () -> insertAnswer(saved.getId(), TENANT, "q1", "3"));
		insertAnswer(saved.getId(), TENANT, "q2", "3");
	}

	@Test
	void anAnswerCannotBelongToAnotherCompany() {
		Submission saved = save(TENANT, newQrCode(TENANT), "RX-GGGG8888", "key-1");
		assertRefused("other company's answer", () -> insertAnswer(saved.getId(), OTHER_TENANT, "q1", "5"));
	}

	@Test
	void aFileNeedsAPositiveSizeAndAUniqueStorageKey() {
		Submission saved = save(TENANT, newQrCode(TENANT), "RX-HHHH9999", "key-1");
		assertRefused("empty file", () -> insertFile(saved.getId(), TENANT, "q4", "k/empty.jpg", 0));
		insertFile(saved.getId(), TENANT, "q4", "k/same.jpg", 10);
		assertRefused("same storage key", () -> insertFile(saved.getId(), TENANT, "q5", "k/same.jpg", 10));
	}

	@Test
	void deletingASubmissionRemovesItsAnswersAndFiles() {
		Submission saved = save(TENANT, newQrCode(TENANT), "RX-KKKK4455", "key-1");
		insertAnswer(saved.getId(), TENANT, "q1", "5");
		insertFile(saved.getId(), TENANT, "q4", "k/gone.jpg", 10);

		this.jdbc.update("DELETE FROM submissions WHERE id = ?", saved.getId());
		assertEquals(0, this.jdbc.queryForObject("SELECT count(*) FROM submission_answers WHERE submission_id = ?",
				Integer.class, saved.getId()));
		assertEquals(0, this.jdbc.queryForObject("SELECT count(*) FROM submission_files WHERE submission_id = ?",
				Integer.class, saved.getId()));
	}

	@Test
	void theCaseCanBeLinkedLater() {
		Submission saved = save(TENANT, newQrCode(TENANT), "RX-LLLL6677", "key-1");
		UUID caseId = UUID.randomUUID();
		saved.linkCase(caseId);
		this.submissions.saveAndFlush(saved);
		this.entityManager.clear();

		assertEquals(caseId, this.submissions.findByTrackingCode("RX-LLLL6677").orElseThrow().getCaseId());
		assertTrue(this.submissions.existsByTrackingCode("RX-LLLL6677"));
	}

}
