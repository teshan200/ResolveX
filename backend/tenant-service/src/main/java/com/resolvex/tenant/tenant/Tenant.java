package com.resolvex.tenant.tenant;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A restaurant chain registered on the platform. */
@Entity
@Table(name = "tenants")
public class Tenant {

	@Id
	private UUID id;

	@Column(name = "company_name", nullable = false)
	private String companyName;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private TenantStatus status;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "terms_accepted_at")
	private Instant termsAcceptedAt;

	protected Tenant() {
	}

	public Tenant(UUID id, String companyName, TenantStatus status, Instant createdAt) {
		this(id, companyName, status, createdAt, null);
	}

	public Tenant(UUID id, String companyName, TenantStatus status, Instant createdAt, Instant termsAcceptedAt) {
		this.id = id;
		this.companyName = companyName;
		this.status = status;
		this.createdAt = createdAt;
		this.termsAcceptedAt = termsAcceptedAt;
	}

	public UUID getId() {
		return this.id;
	}

	public String getCompanyName() {
		return this.companyName;
	}

	public TenantStatus getStatus() {
		return this.status;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

	public Instant getTermsAcceptedAt() {
		return this.termsAcceptedAt;
	}

	/** Activates a tenant that was waiting for verification. A suspended tenant stays suspended. */
	public void activateIfPending() {
		if (this.status == TenantStatus.PENDING) {
			this.status = TenantStatus.ACTIVE;
		}
	}

}
