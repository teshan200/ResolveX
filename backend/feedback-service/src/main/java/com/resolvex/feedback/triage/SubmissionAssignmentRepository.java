package com.resolvex.feedback.triage;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SubmissionAssignmentRepository extends JpaRepository<SubmissionAssignment, UUID> {

	Optional<SubmissionAssignment> findBySubmissionIdAndTenantId(UUID submissionId, UUID tenantId);

	/** For the retry job, which works for every company: complaints without a ticket, the longest-waiting ones first. */
	List<SubmissionAssignment> findTop20ByTicketCreatedAtIsNullAndTicketNextAttemptAtLessThanEqualOrderByTicketNextAttemptAt(
			Instant now);

}
