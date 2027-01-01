package com.resolvex.feedback.triage;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.resolvex.feedback.form.FormVersion;
import com.resolvex.feedback.form.FormVersionRepository;
import com.resolvex.feedback.submission.Submission;
import com.resolvex.feedback.submission.SubmissionAnswerRepository;
import com.resolvex.feedback.submission.SubmissionRepository;

import tools.jackson.databind.json.JsonMapper;

/**
 * Classifies a saved submission and, for a complaint, records who gets it and has its ticket made. It never fails the caller: whatever goes
 * wrong, the submission is already saved and its row stays PENDING.
 *
 * <p>
 * Without a written comment, low stars are always a complaint. Stars alone are decided here, without the model: low
 * ones go to the Branch Manager, high ones are praise.
 */
@Service
public class TriageService {

	static final String BRANCH_MANAGER = "Branch Manager";

	/** The wait doubles with every failure, up to this. It never gives up: no complaint may be dropped. */
	static final Duration LONGEST_WAIT = Duration.ofHours(1);

	private static final Logger log = LoggerFactory.getLogger(TriageService.class);

	private final SubmissionRepository submissions;

	private final SubmissionAnswerRepository answers;

	private final FormVersionRepository versions;

	private final SubmissionTriageRepository triages;

	private final SubmissionAssignmentRepository assignments;

	private final RoutingClient routing;

	private final AiTriageClient ai;

	private final ComplaintTicketService tickets;

	private final TriageProperties properties;

	private final TransactionTemplate transaction;

	private final JsonMapper json;

	private final Clock clock;

	public TriageService(SubmissionRepository submissions, SubmissionAnswerRepository answers,
			FormVersionRepository versions, SubmissionTriageRepository triages,
			SubmissionAssignmentRepository assignments, RoutingClient routing, AiTriageClient ai,
			ComplaintTicketService tickets, TriageProperties properties,
			PlatformTransactionManager transactionManager, JsonMapper json, Clock clock) {
		this.submissions = submissions;
		this.answers = answers;
		this.versions = versions;
		this.triages = triages;
		this.assignments = assignments;
		this.routing = routing;
		this.ai = ai;
		this.tickets = tickets;
		this.properties = properties;
		this.transaction = new TransactionTemplate(transactionManager);
		this.json = json;
		this.clock = clock;
	}

	/** What is needed to classify one submission. */
	private record Work(UUID tenantId, UUID branchId, FeedbackText.Read feedback) {
	}

	/** Classifies the submission if it is still waiting. Without the internal key it is left waiting. */
	public void triage(UUID submissionId) {
		if (this.properties.internalApiKey() == null || this.properties.internalApiKey().isBlank()) {
			return;
		}
		try {
			Work work = this.transaction.execute((status) -> read(submissionId));
			if (work == null) {
				return;
			}
			// The calls are made outside a transaction, so no database connection is held while waiting.
			RoutingHierarchy hierarchy = this.routing.forBranch(work.tenantId(), work.branchId());
			TriageResult result = decide(work.feedback(), hierarchy);
			this.transaction.executeWithoutResult((status) -> save(submissionId, hierarchy, result));
		}
		catch (RuntimeException ex) {
			// Only the kind of failure is logged, never what the customer wrote.
			log.warn("Triage of submission {} did not work: {}", submissionId, ex.getMessage());
			postpone(submissionId);
			return;
		}
		this.tickets.create(submissionId);
	}

	/** Tries again the submissions whose turn has come. */
	public void retryDue() {
		if (this.properties.internalApiKey() == null || this.properties.internalApiKey().isBlank()) {
			return;
		}
		this.triages
			.findTop20ByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAt(TriageStatus.PENDING,
					this.clock.instant())
			.forEach((waiting) -> triage(waiting.getSubmissionId()));
	}

	/** 1, 2, 4, 8... minutes after the 1st, 2nd, 3rd, 4th failure. */
	static Duration waitAfter(int earlierFailures) {
		Duration wait = Duration.ofMinutes(1L << Math.min(earlierFailures, 10));
		return (wait.compareTo(LONGEST_WAIT) < 0) ? wait : LONGEST_WAIT;
	}

	private Work read(UUID submissionId) {
		SubmissionTriage triage = this.triages.findById(submissionId).orElse(null);
		if (triage == null || triage.getStatus() != TriageStatus.PENDING) {
			return null;
		}
		Submission submission = this.submissions.findById(submissionId).orElseThrow();
		FormVersion version = this.versions.findById(submission.getFormVersionId()).orElseThrow();
		FeedbackText.Read feedback = FeedbackText.of(version.getQuestions(),
				this.answers.findBySubmissionIdAndTenantId(submissionId, submission.getTenantId()), this.json);
		return new Work(submission.getTenantId(), submission.getBranchId(), feedback);
	}

	private TriageResult decide(FeedbackText.Read feedback, RoutingHierarchy hierarchy) {
		// Only a photo or contact details: a person has to look at it.
		if (feedback.text().isEmpty()) {
			return forTheManager(hierarchy);
		}
		if (feedback.onlyStars()) {
			return feedback.lowRating() ? forTheManager(hierarchy)
					: new TriageResult(Sentiment.PRAISE, null, null, null, false, null, null, false);
		}
		TriageResult result = this.ai.classify(feedback.text(), hierarchy.levels());
		if (!feedback.comment() && feedback.lowRating() && result.sentiment() == Sentiment.PRAISE) {
			return forTheManager(hierarchy);
		}
		return result;
	}

	/** A complaint nobody could place: the Branch Manager looks at it. */
	private static TriageResult forTheManager(RoutingHierarchy hierarchy) {
		int managerLevel = hierarchy.levels()
			.stream()
			.filter((level) -> level.designations().contains(BRANCH_MANAGER))
			.mapToInt(RoutingHierarchy.Level::level)
			.findFirst()
			.orElseThrow(() -> new TriageUnavailableException("The hierarchy has no Branch Manager level"));
		return new TriageResult(Sentiment.COMPLAINT, BRANCH_MANAGER, managerLevel, null, false, Priority.NORMAL, null,
				true);
	}

	private void save(UUID submissionId, RoutingHierarchy hierarchy, TriageResult result) {
		SubmissionTriage triage = this.triages.findById(submissionId).orElseThrow();
		if (triage.getStatus() != TriageStatus.PENDING) {
			return;
		}
		boolean complaint = result.sentiment() == Sentiment.COMPLAINT;
		triage.complete(result.sentiment(), complaint ? result.priority() : null, result.confidence(),
				result.needsReview(), this.clock.instant());
		this.triages.save(triage);
		if (complaint) {
			boolean unfilled = BRANCH_MANAGER.equals(result.assignedDesignation())
					&& !hierarchy.branchManagerFilled();
			this.assignments.save(new SubmissionAssignment(submissionId, triage.getTenantId(),
					result.assignedDesignation(), result.assignedLevel(), unfilled, result.accusedDesignation(),
					result.againstBranchManager(), this.clock.instant()));
		}
	}

	private void postpone(UUID submissionId) {
		try {
			this.transaction.executeWithoutResult((status) -> this.triages.findById(submissionId)
				.filter((triage) -> triage.getStatus() == TriageStatus.PENDING)
				.ifPresent((triage) -> {
					triage.retryAt(this.clock.instant().plus(waitAfter(triage.getAttempts())));
					this.triages.save(triage);
				}));
		}
		catch (RuntimeException ex) {
			log.warn("Could not record the failed triage of submission {}", submissionId);
		}
	}

}
