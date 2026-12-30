package com.resolvex.feedback.triage;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SubmissionAssignmentRepository extends JpaRepository<SubmissionAssignment, UUID> {

	Optional<SubmissionAssignment> findBySubmissionIdAndTenantId(UUID submissionId, UUID tenantId);

}
