package com.resolvex.feedback.triage;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SubmissionTriageRepository extends JpaRepository<SubmissionTriage, UUID> {

	Optional<SubmissionTriage> findBySubmissionIdAndTenantId(UUID submissionId, UUID tenantId);

	/** For the retry job, which works for every company: the longest-waiting ones first, a few at a time. */
	List<SubmissionTriage> findTop20ByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAt(TriageStatus status,
			Instant now);

}
