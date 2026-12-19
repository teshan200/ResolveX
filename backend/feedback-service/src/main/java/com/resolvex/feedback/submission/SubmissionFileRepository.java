package com.resolvex.feedback.submission;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SubmissionFileRepository extends JpaRepository<SubmissionFile, UUID> {

	List<SubmissionFile> findBySubmissionIdAndTenantId(UUID submissionId, UUID tenantId);

}
