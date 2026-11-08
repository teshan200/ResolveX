package com.resolvex.tenant.user;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Our record of a person who signs in through Asgardeo. Credentials live in Asgardeo; the tenant
 * and the role live here, so they cannot be changed from the browser or from the user's own
 * Asgardeo profile.
 */
@Entity
@Table(name = "tenant_users")
public class TenantUser {

	@Id
	private UUID id;

	@Column(name = "asgardeo_sub", nullable = false, unique = true)
	private String asgardeoSub;

	@Column(name = "tenant_id", nullable = false)
	private UUID tenantId;

	@Column(nullable = false)
	private String email;

	@Column(name = "full_name", nullable = false)
	private String fullName;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private UserRole role;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private UserStatus status;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	private String phone;

	@Column(name = "email_verified_at")
	private Instant emailVerifiedAt;

	protected TenantUser() {
	}

	public TenantUser(UUID id, String asgardeoSub, UUID tenantId, String email, String fullName, UserRole role,
			UserStatus status, Instant createdAt) {
		this(id, asgardeoSub, tenantId, email, fullName, null, role, status, createdAt);
	}

	public TenantUser(UUID id, String asgardeoSub, UUID tenantId, String email, String fullName, String phone,
			UserRole role, UserStatus status, Instant createdAt) {
		this.id = id;
		this.asgardeoSub = asgardeoSub;
		this.tenantId = tenantId;
		this.email = email;
		this.fullName = fullName;
		this.phone = phone;
		this.role = role;
		this.status = status;
		this.createdAt = createdAt;
	}

	public UUID getId() {
		return this.id;
	}

	public String getAsgardeoSub() {
		return this.asgardeoSub;
	}

	public UUID getTenantId() {
		return this.tenantId;
	}

	public String getEmail() {
		return this.email;
	}

	public String getFullName() {
		return this.fullName;
	}

	public String getPhone() {
		return this.phone;
	}

	public Instant getEmailVerifiedAt() {
		return this.emailVerifiedAt;
	}

	/** Records the first time the email was confirmed; later confirmations change nothing. */
	public void markEmailVerified(Instant now) {
		if (this.emailVerifiedAt == null) {
			this.emailVerifiedAt = now;
		}
	}

	public UserRole getRole() {
		return this.role;
	}

	public UserStatus getStatus() {
		return this.status;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

}
