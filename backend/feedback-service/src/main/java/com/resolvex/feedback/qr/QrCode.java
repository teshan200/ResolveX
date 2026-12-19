package com.resolvex.feedback.qr;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A QR code of one tenant that opens one of its feedback forms. {@code branchId} belongs to org-service and is only
 * stored here; {@code branchName} is a copy taken when the code was generated.
 */
@Entity
@Table(name = "qr_codes")
public class QrCode {

	@Id
	private UUID id;

	@Column(name = "tenant_id", nullable = false, updatable = false)
	private UUID tenantId;

	@Column(name = "display_id", nullable = false, updatable = false)
	private String displayId;

	@Column(nullable = false)
	private String name;

	@Column(name = "form_id", nullable = false, updatable = false)
	private UUID formId;

	@Column(name = "branch_id", nullable = false, updatable = false)
	private UUID branchId;

	@Column(name = "branch_name", nullable = false, updatable = false)
	private String branchName;

	@Column(name = "public_code", nullable = false, updatable = false)
	private String publicCode;

	@Column(nullable = false)
	private boolean enabled;

	@Column(name = "created_by_subject", nullable = false, updatable = false)
	private String createdBySubject;

	@Column(name = "created_by_name", nullable = false, updatable = false)
	private String createdByName;

	@Column(name = "created_by_role", nullable = false, updatable = false)
	private String createdByRole;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected QrCode() {
	}

	public QrCode(UUID id, UUID tenantId, String displayId, String name, UUID formId, UUID branchId, String branchName,
			String publicCode, String createdBySubject, String createdByName, String createdByRole, Instant now) {
		this.id = id;
		this.tenantId = tenantId;
		this.displayId = displayId;
		this.name = name;
		this.formId = formId;
		this.branchId = branchId;
		this.branchName = branchName;
		this.publicCode = publicCode;
		this.enabled = true;
		this.createdBySubject = createdBySubject;
		this.createdByName = createdByName;
		this.createdByRole = createdByRole;
		this.createdAt = now;
		this.updatedAt = now;
	}

	public UUID getId() {
		return this.id;
	}

	public UUID getTenantId() {
		return this.tenantId;
	}

	public String getDisplayId() {
		return this.displayId;
	}

	public String getName() {
		return this.name;
	}

	public UUID getFormId() {
		return this.formId;
	}

	public UUID getBranchId() {
		return this.branchId;
	}

	public String getBranchName() {
		return this.branchName;
	}

	public String getPublicCode() {
		return this.publicCode;
	}

	public boolean isEnabled() {
		return this.enabled;
	}

	public String getCreatedBySubject() {
		return this.createdBySubject;
	}

	public String getCreatedByName() {
		return this.createdByName;
	}

	public String getCreatedByRole() {
		return this.createdByRole;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

	public Instant getUpdatedAt() {
		return this.updatedAt;
	}

	public void setEnabled(boolean enabled, Instant now) {
		this.enabled = enabled;
		this.updatedAt = now;
	}

}
