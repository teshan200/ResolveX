package com.resolvex.feedback.triage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;

import com.resolvex.feedback.submission.Submission;
import com.resolvex.feedback.submission.SubmissionRepository;

/** The triage and assignment tables against the real schema. Each test rolls back. */
@SpringBootTest
@Transactional
class TriageStorageTests {

	private final UUID tenant = UUID.randomUUID();

	private UUID submissionId;

	@Autowired
	private SubmissionRepository submissions;

	@Autowired
	private SubmissionTriageRepository triages;

	@Autowired
	private SubmissionAssignmentRepository assignments;

	@Autowired
	private EntityManager entityManager;

	@Autowired
	private JdbcTemplate jdbc;

	@BeforeEach
	void aSubmission() {
		UUID formId = UUID.randomUUID();
		UUID versionId = UUID.randomUUID();
		UUID qrId = UUID.randomUUID();
		UUID branch = UUID.randomUUID();
		this.jdbc.update("INSERT INTO forms (id, tenant_id, status) VALUES (?, ?, 'ACTIVE')", formId, this.tenant);
		this.jdbc.update("INSERT INTO form_versions (id, form_id, tenant_id, number, state, name, published_at)"
				+ " VALUES (?, ?, ?, 1, 'PUBLISHED', 'Guest feedback', now())", versionId, formId, this.tenant);
		this.jdbc.update("INSERT INTO qr_codes (id, tenant_id, display_id, name, form_id, branch_id, branch_name,"
				+ " public_code, created_by_subject, created_by_name, created_by_role)"
				+ " VALUES (?, ?, 'QR-1', 'Door', ?, ?, 'Colombo', ?, 'sub', 'Manager', 'BRANCH_MANAGER')", qrId,
				this.tenant, formId, branch, UUID.randomUUID().toString());
		this.submissionId = this.submissions.saveAndFlush(new Submission(UUID.randomUUID(), this.tenant, qrId,
				versionId, branch, "RX-TRAG2345", "key-1", Instant.now())).getId();
	}

	@Test
	void aSubmissionWaitsThenIsCompletedAndAssigned() {
		SubmissionTriage waiting = this.triages
			.saveAndFlush(new SubmissionTriage(this.submissionId, this.tenant, Instant.now()));
		assertEquals(TriageStatus.PENDING, waiting.getStatus());

		waiting.complete(Sentiment.COMPLAINT, Priority.HIGH, 0.8, false, Instant.now());
		this.assignments.save(new SubmissionAssignment(this.submissionId, this.tenant, "Head Waiter", 2, false,
				"Waiter / Waitress", false, Instant.now()));
		this.entityManager.flush();
		this.entityManager.clear();

		SubmissionTriage done = this.triages.findBySubmissionIdAndTenantId(this.submissionId, this.tenant)
			.orElseThrow();
		assertEquals(TriageStatus.DONE, done.getStatus());
		assertEquals(Priority.HIGH, done.getPriority());
		assertEquals("Head Waiter", this.assignments.findBySubmissionIdAndTenantId(this.submissionId, this.tenant)
			.orElseThrow()
			.getDesignation());
		assertTrue(this.triages.findBySubmissionIdAndTenantId(this.submissionId, UUID.randomUUID()).isEmpty());
	}

	@Test
	void theDatabaseRefusesATriageForAnotherCompany() {
		assertThrows(DataIntegrityViolationException.class,
				() -> this.jdbc.update(
						"INSERT INTO submission_triage (submission_id, tenant_id, status) VALUES (?, ?, 'PENDING')",
						this.submissionId, UUID.randomUUID()));
	}

	@Test
	void theDatabaseRefusesDoneWithoutAResult() {
		assertThrows(DataIntegrityViolationException.class,
				() -> this.jdbc.update(
						"INSERT INTO submission_triage (submission_id, tenant_id, status) VALUES (?, ?, 'DONE')",
						this.submissionId, this.tenant));
	}

}
