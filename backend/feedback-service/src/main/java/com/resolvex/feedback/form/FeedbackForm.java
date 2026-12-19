package com.resolvex.feedback.form;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A feedback form of one tenant. The questions live in its {@link FormVersion}s; this row only says whether
 * customers may use the form.
 */
@Entity
@Table(name = "forms")
public class FeedbackForm {

	@Id
	private UUID id;

	@Column(name = "tenant_id", nullable = false, updatable = false)
	private UUID tenantId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private FormStatus status;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected FeedbackForm() {
	}

	public FeedbackForm(UUID id, UUID tenantId, Instant now) {
		this.id = id;
		this.tenantId = tenantId;
		this.status = FormStatus.ACTIVE;
		this.createdAt = now;
		this.updatedAt = now;
	}

	public UUID getId() {
		return this.id;
	}

	public UUID getTenantId() {
		return this.tenantId;
	}

	public FormStatus getStatus() {
		return this.status;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

	public Instant getUpdatedAt() {
		return this.updatedAt;
	}

	public void changeStatus(FormStatus status, Instant now) {
		this.status = status;
		this.updatedAt = now;
	}

	/** Records that one of the form's versions changed, so lists can sort by "last updated". */
	public void touch(Instant now) {
		this.updatedAt = now;
	}

}
