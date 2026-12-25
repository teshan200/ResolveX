package com.resolvex.tenant.platform;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One thing a super admin did to a company. Entries are only ever added. */
@Entity
@Table(name = "platform_audit_log")
public class AuditEntry {

	@Id
	private UUID id;

	@Column(name = "actor_user_email", nullable = false)
	private String actorEmail;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 40)
	private AuditAction action;

	@Column(name = "target_tenant_id", nullable = false)
	private UUID targetTenantId;

	@Column(nullable = false, length = 500)
	private String reason;

	@Column(length = 500)
	private String details;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected AuditEntry() {
	}

	AuditEntry(String actorEmail, AuditAction action, UUID targetTenantId, String reason, String details, Instant now) {
		this.id = UUID.randomUUID();
		this.actorEmail = actorEmail;
		this.action = action;
		this.targetTenantId = targetTenantId;
		this.reason = reason;
		this.details = details;
		this.createdAt = now;
	}

	String getActorEmail() {
		return this.actorEmail;
	}

	AuditAction getAction() {
		return this.action;
	}

	String getDetails() {
		return this.details;
	}

	String getReason() {
		return this.reason;
	}

}
