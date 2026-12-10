package com.resolvex.tenant.verification;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface EmailVerificationRepository extends JpaRepository<EmailVerification, UUID> {

	Optional<EmailVerification> findByTokenHash(String tokenHash);

	Optional<EmailVerification> findFirstByUserIdOrderByCreatedAtDesc(UUID userId);

	/** Links that were sent but never used, so a resend can invalidate them. */
	void deleteByUserIdAndConsumedAtIsNull(UUID userId);

}
