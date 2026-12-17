package com.resolvex.feedback.submission;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SubmissionRepository extends JpaRepository<Submission, UUID> {

	/** A retried request (same key on the same QR code) finds the submission it already created. */
	Optional<Submission> findByQrCodeIdAndIdempotencyKey(UUID qrCodeId, String idempotencyKey);

	/** The customer's lookup. The code is unique across all companies, so no tenant is needed. */
	Optional<Submission> findByTrackingCode(String trackingCode);

	boolean existsByTrackingCode(String trackingCode);

}
