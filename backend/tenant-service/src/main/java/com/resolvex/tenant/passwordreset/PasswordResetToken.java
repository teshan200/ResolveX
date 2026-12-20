package com.resolvex.tenant.passwordreset;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One password reset link that was issued. Only the hash of its token is stored. */
@Entity
@Table(name = "password_reset_tokens")
public class PasswordResetToken {

	@Id
	private UUID id;

	@Column(name = "user_id", nullable = false)
	private UUID userId;

	@Column(name = "token_hash", nullable = false, unique = true, length = 64)
	private String tokenHash;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "expires_at", nullable = false)
	private Instant expiresAt;

	@Column(name = "consumed_at")
	private Instant consumedAt;

	protected PasswordResetToken() {
	}

	PasswordResetToken(UUID userId, String tokenHash, Instant createdAt, Instant expiresAt) {
		this.id = UUID.randomUUID();
		this.userId = userId;
		this.tokenHash = tokenHash;
		this.createdAt = createdAt;
		this.expiresAt = expiresAt;
	}

	UUID getUserId() {
		return this.userId;
	}

	Instant getCreatedAt() {
		return this.createdAt;
	}

	boolean usableAt(Instant now) {
		return this.consumedAt == null && now.isBefore(this.expiresAt);
	}

	void markConsumed(Instant now) {
		this.consumedAt = now;
	}

}
