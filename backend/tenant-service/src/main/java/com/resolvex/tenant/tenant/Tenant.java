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

	@Column(name = "platform", nullable = false)
	private boolean platform;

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

	/** The company that ResolveX\'s own staff belong to. It is not a customer and never counts as one. */
	public static Tenant platform(UUID id, String name, Instant now) {
		Tenant tenant = new Tenant(id, name, TenantStatus.ACTIVE, now, now);
		tenant.platform = true;
		return tenant;
	}

	public boolean isPlatform() {
		return this.platform;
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

	/** Locks every user of the company out until it is reactivated. */
	public void suspend() {
		this.status = TenantStatus.SUSPENDED;
	}

	public void reactivate() {
		this.status = TenantStatus.ACTIVE;
	}

	/** Removes the company without erasing it: nobody can sign in, and its emails stay taken. */
	public void delete() {
		this.status = TenantStatus.DELETED;
	}

	/** Activates a tenant that was waiting for verification. A suspended tenant stays suspended. */
	public void activateIfPending() {
		if (this.status == TenantStatus.PENDING) {
			this.status = TenantStatus.ACTIVE;
		}
	}

}
