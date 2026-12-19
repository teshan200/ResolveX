package com.resolvex.feedback.submission;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SubmissionAnswerRepository extends JpaRepository<SubmissionAnswer, UUID> {

	List<SubmissionAnswer> findBySubmissionIdAndTenantId(UUID submissionId, UUID tenantId);

}
