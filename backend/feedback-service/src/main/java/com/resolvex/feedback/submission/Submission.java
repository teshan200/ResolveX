package com.resolvex.feedback.submission;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One form a customer submitted after scanning a QR code. Never changed after it is saved, except for the case id. */
@Entity
@Table(name = "submissions")
public class Submission {

	@Id
	private UUID id;

	@Column(name = "tenant_id", nullable = false, updatable = false)
	private UUID tenantId;

	@Column(name = "qr_code_id", nullable = false, updatable = false)
	private UUID qrCodeId;

	@Column(name = "form_version_id", nullable = false, updatable = false)
	private UUID formVersionId;

	@Column(name = "branch_id", nullable = false, updatable = false)
	private UUID branchId;

	@Column(name = "tracking_code", nullable = false, updatable = false)
	private String trackingCode;

	@Column(name = "idempotency_key", nullable = false, updatable = false)
	private String idempotencyKey;

	/** Set by the ticket service when it creates the case; empty until then. */
	@Column(name = "case_id")
	private UUID caseId;

	@Column(name = "submitted_at", nullable = false, updatable = false)
	private Instant submittedAt;

	protected Submission() {
	}

	public Submission(UUID id, UUID tenantId, UUID qrCodeId, UUID formVersionId, UUID branchId, String trackingCode,
			String idempotencyKey, Instant submittedAt) {
		this.id = id;
		this.tenantId = tenantId;
		this.qrCodeId = qrCodeId;
		this.formVersionId = formVersionId;
		this.branchId = branchId;
		this.trackingCode = trackingCode;
		this.idempotencyKey = idempotencyKey;
		this.submittedAt = submittedAt;
	}

	public void linkCase(UUID caseId) {
		this.caseId = caseId;
	}

	public UUID getId() {
		return this.id;
	}

	public UUID getTenantId() {
		return this.tenantId;
	}

	public UUID getQrCodeId() {
		return this.qrCodeId;
	}

	public UUID getFormVersionId() {
		return this.formVersionId;
	}

	public UUID getBranchId() {
		return this.branchId;
	}

	public String getTrackingCode() {
		return this.trackingCode;
	}

	public String getIdempotencyKey() {
		return this.idempotencyKey;
	}

	public UUID getCaseId() {
		return this.caseId;
	}

	public Instant getSubmittedAt() {
		return this.submittedAt;
	}

}
