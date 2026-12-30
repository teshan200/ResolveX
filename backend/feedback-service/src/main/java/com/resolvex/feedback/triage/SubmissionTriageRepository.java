package com.resolvex.feedback.triage;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SubmissionTriageRepository extends JpaRepository<SubmissionTriage, UUID> {

	Optional<SubmissionTriage> findBySubmissionIdAndTenantId(UUID submissionId, UUID tenantId);

}
