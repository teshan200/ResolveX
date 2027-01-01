package com.resolvex.feedback.triage;

import java.time.Clock;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.ResourceAccessException;

import com.resolvex.feedback.form.FormVersion;
import com.resolvex.feedback.form.FormVersionRepository;
import com.resolvex.feedback.qr.QrCode;
import com.resolvex.feedback.qr.QrCodeRepository;
import com.resolvex.feedback.submission.Submission;
import com.resolvex.feedback.submission.SubmissionAnswerRepository;
import com.resolvex.feedback.submission.SubmissionRepository;

import tools.jackson.databind.json.JsonMapper;

/**
 * Turns a classified complaint into a ticket for the staff. It never fails the caller: a complaint without a ticket is
 * tried again until it has one.
 */
@Service
public class ComplaintTicketService {

	private static final Logger log = LoggerFactory.getLogger(ComplaintTicketService.class);

	private final SubmissionRepository submissions;

	private final SubmissionAnswerRepository answers;

	private final FormVersionRepository versions;

	private final QrCodeRepository codes;

	private final SubmissionTriageRepository triages;

	private final SubmissionAssignmentRepository assignments;

	private final TicketServiceClient tickets;

	private final TriageProperties properties;

	private final TransactionTemplate transaction;

	private final JsonMapper json;

	private final Clock clock;

	public ComplaintTicketService(SubmissionRepository submissions, SubmissionAnswerRepository answers,
			FormVersionRepository versions, QrCodeRepository codes, SubmissionTriageRepository triages,
			SubmissionAssignmentRepository assignments, TicketServiceClient tickets, TriageProperties properties,
			PlatformTransactionManager transactionManager, JsonMapper json, Clock clock) {
		this.submissions = submissions;
		this.answers = answers;
		this.versions = versions;
		this.codes = codes;
		this.triages = triages;
		this.assignments = assignments;
		this.tickets = tickets;
		this.properties = properties;
		this.transaction = new TransactionTemplate(transactionManager);
		this.json = json;
		this.clock = clock;
	}

	private record Work(UUID tenantId, NewTicket ticket) {
	}

	/** Makes the ticket if the submission is a complaint that has none yet. */
	public void create(UUID submissionId) {
		tryToCreate(submissionId);
	}

	/** Tries again the complaints whose turn has come. */
	public void retryDue() {
		if (this.properties.internalApiKey() == null || this.properties.internalApiKey().isBlank()) {
			return;
		}
		for (SubmissionAssignment waiting : this.assignments
			.findTop20ByTicketCreatedAtIsNullAndTicketNextAttemptAtLessThanEqualOrderByTicketNextAttemptAt(
					this.clock.instant())) {
			if (!tryToCreate(waiting.getSubmissionId())) {
				return;
			}
		}
	}

	/** False when ticket-service cannot be reached, so that trying the next complaint now makes no sense. */
	private boolean tryToCreate(UUID submissionId) {
		try {
			Work work = this.transaction.execute((status) -> read(submissionId));
			if (work == null) {
				return true;
			}
			// The call is made outside a transaction, so no database connection is held while waiting.
			this.tickets.create(work.tenantId(), work.ticket());
			this.transaction.executeWithoutResult((status) -> this.assignments.findById(submissionId)
				.ifPresent((assignment) -> {
					assignment.ticketCreated(this.clock.instant());
					this.assignments.save(assignment);
				}));
			return true;
		}
		catch (RuntimeException ex) {
			// Only the kind of failure is logged: an answer could repeat what the customer wrote.
			log.warn("The ticket of submission {} could not be created: {}", submissionId,
					ex.getClass().getSimpleName());
			postpone(submissionId);
			return !(ex instanceof ResourceAccessException);
		}
	}

	private void postpone(UUID submissionId) {
		try {
			this.transaction.executeWithoutResult((status) -> this.assignments.findById(submissionId)
				.filter((assignment) -> assignment.getTicketCreatedAt() == null)
				.ifPresent((assignment) -> {
					assignment.retryTicketAt(this.clock.instant()
						.plus(TriageService.waitAfter(assignment.getTicketAttempts())));
					this.assignments.save(assignment);
				}));
		}
		catch (RuntimeException ex) {
			log.warn("Could not record the failed ticket of submission {}", submissionId);
		}
	}

	private Work read(UUID submissionId) {
		SubmissionAssignment assignment = this.assignments.findById(submissionId).orElse(null);
		if (assignment == null || assignment.getTicketCreatedAt() != null) {
			return null;
		}
		UUID tenantId = assignment.getTenantId();
		SubmissionTriage triage = this.triages.findById(submissionId).orElseThrow();
		Submission submission = this.submissions.findById(submissionId).orElseThrow();
		FormVersion version = this.versions.findById(submission.getFormVersionId()).orElseThrow();
		QrCode code = this.codes.findByIdAndTenantId(submission.getQrCodeId(), tenantId).orElseThrow();
		String description = FeedbackText
			.of(version.getQuestions(), this.answers.findBySubmissionIdAndTenantId(submissionId, tenantId), this.json)
			.forStaff();
		return new Work(tenantId,
				new NewTicket(submission.getTrackingCode(), submission.getBranchId(), code.getBranchName(),
						code.getName(), description, triage.getPriority(), assignment.getDesignation(),
						assignment.getAssignedLevel(), assignment.getAccusedDesignation(),
						assignment.isAgainstBranchManager(), triage.isNeedsReview(), triage.getConfidence(),
						submission.getSubmittedAt()));
	}

}
