package com.resolvex.org.branch;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One outlet of a restaurant chain. Belongs to exactly one tenant. */
@Entity
@Table(name = "branches")
public class Branch {

	@Id
	private UUID id;

	@Column(name = "tenant_id", nullable = false, updatable = false)
	private UUID tenantId;

	@Column(nullable = false)
	private String name;

	@Column(nullable = false)
	private String address;

	@Column(nullable = false)
	private String phone;

	@Column(nullable = false)
	private String email;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private BranchStatus status;

	/** The employee who manages this branch. Null while the branch is Unassigned. */
	@Column(name = "manager_employee_id")
	private UUID managerEmployeeId;

	@Column(name = "manager_since")
	private Instant managerSince;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected Branch() {
	}

	public Branch(UUID id, UUID tenantId, String name, String address, String phone, String email,
			BranchStatus status, Instant now) {
		this.id = id;
		this.tenantId = tenantId;
		this.name = name;
		this.address = address;
		this.phone = phone;
		this.email = email;
		this.status = status;
		this.createdAt = now;
		this.updatedAt = now;
	}

	public UUID getId() {
		return this.id;
	}

	public UUID getTenantId() {
		return this.tenantId;
	}

	public String getName() {
		return this.name;
	}

	public String getAddress() {
		return this.address;
	}

	public String getPhone() {
		return this.phone;
	}

	public String getEmail() {
		return this.email;
	}

	public BranchStatus getStatus() {
		return this.status;
	}

	public UUID getManagerEmployeeId() {
		return this.managerEmployeeId;
	}

	public Instant getManagerSince() {
		return this.managerSince;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

	public Instant getUpdatedAt() {
		return this.updatedAt;
	}

	/** Makes this employee the manager of the branch. */
	public void assignManager(UUID employeeId, Instant now) {
		this.managerEmployeeId = employeeId;
		this.managerSince = now;
		this.updatedAt = now;
	}

	/** The branch has no manager (Unassigned). */
	public void clearManager(Instant now) {
		this.managerEmployeeId = null;
		this.managerSince = null;
		this.updatedAt = now;
	}

	/** Changes the given details. A null argument leaves that detail as it is. */
	public void update(String name, String address, String phone, String email, BranchStatus status, Instant now) {
		if (name != null) {
			this.name = name;
		}
		if (address != null) {
			this.address = address;
		}
		if (phone != null) {
			this.phone = phone;
		}
		if (email != null) {
			this.email = email;
		}
		if (status != null) {
			this.status = status;
		}
		this.updatedAt = now;
	}

}
