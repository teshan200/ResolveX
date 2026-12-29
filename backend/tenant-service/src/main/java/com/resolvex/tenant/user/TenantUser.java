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

	/** The employee record (in org-service) this account belongs to. Null for administrators. */
	@Column(name = "employee_id")
	private UUID employeeId;

	@Column(name = "email_verified_at")
	private Instant emailVerifiedAt;

	/** Written only by TenantUserRepository.seen, so that saving a user never rewinds it. */
	@Column(name = "last_seen_at", insertable = false, updatable = false)
	private Instant lastSeenAt;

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

	/** The account of an employee: signs in like anyone else, but their email is only confirmed when they accept the invite. */
	public static TenantUser forEmployee(UUID id, String asgardeoSub, UUID tenantId, UUID employeeId, String email,
			String fullName, UserRole role, Instant createdAt) {
		TenantUser user = new TenantUser(id, asgardeoSub, tenantId, email, fullName, role, UserStatus.ACTIVE, createdAt);
		user.employeeId = employeeId;
		return user;
	}

	public UUID getEmployeeId() {
		return this.employeeId;
	}

	public void changeRole(UserRole role) {
		this.role = role;
	}

	public void changeName(String fullName) {
		this.fullName = fullName;
	}

	/** The person now signs in as someone else (their email changed), so the new login has not been confirmed yet. */
	public void changeIdentity(String asgardeoSub, String email) {
		this.asgardeoSub = asgardeoSub;
		this.email = email;
		this.emailVerifiedAt = null;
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

	public Instant getLastSeenAt() {
		return this.lastSeenAt;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

}
