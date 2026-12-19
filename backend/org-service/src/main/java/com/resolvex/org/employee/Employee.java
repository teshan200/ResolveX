package com.resolvex.org.employee;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A person who works at one branch of a company. Belongs to exactly one tenant. */
@Entity
@Table(name = "employees")
public class Employee {

	@Id
	private UUID id;

	@Column(name = "tenant_id", nullable = false, updatable = false)
	private UUID tenantId;

	@Column(name = "branch_id", nullable = false)
	private UUID branchId;

	@Column(name = "full_name", nullable = false)
	private String fullName;

	@Column(nullable = false)
	private String email;

	/** Their job title. Null for a Branch Manager, whose level is not a designation. */
	@Column(name = "designation_id")
	private UUID designationId;

	@Column(name = "is_branch_manager", nullable = false)
	private boolean branchManager;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private EmployeeStatus status;

	@Column(name = "last_active_at")
	private Instant lastActiveAt;

	@Column(name = "removed_at")
	private Instant removedAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected Employee() {
	}

	public Employee(UUID id, UUID tenantId, UUID branchId, String fullName, String email, UUID designationId,
			boolean branchManager, EmployeeStatus status, Instant now) {
		this.id = id;
		this.tenantId = tenantId;
		this.branchId = branchId;
		this.fullName = fullName;
		this.email = email;
		this.designationId = designationId;
		this.branchManager = branchManager;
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

	public UUID getBranchId() {
		return this.branchId;
	}

	public String getFullName() {
		return this.fullName;
	}

	public String getEmail() {
		return this.email;
	}

	public UUID getDesignationId() {
		return this.designationId;
	}

	public boolean isBranchManager() {
		return this.branchManager;
	}

	public EmployeeStatus getStatus() {
		return this.status;
	}

	public Instant getLastActiveAt() {
		return this.lastActiveAt;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

	/** Changes the given details. A null argument leaves that detail as it is. */
	public void update(String fullName, String email, EmployeeStatus status, Instant now) {
		if (fullName != null) {
			this.fullName = fullName;
		}
		if (email != null) {
			this.email = email;
		}
		if (status != null) {
			this.status = status;
		}
		this.updatedAt = now;
	}

	public void moveTo(UUID branchId, Instant now) {
		this.branchId = branchId;
		this.updatedAt = now;
	}

	/** An ordinary employee with this designation. */
	public void setDesignation(UUID designationId, Instant now) {
		this.designationId = designationId;
		this.branchManager = false;
		this.updatedAt = now;
	}

	/** Branch Manager of their branch: the level above the ordinary ones, so no designation. */
	public void makeBranchManager(Instant now) {
		this.designationId = null;
		this.branchManager = true;
		this.updatedAt = now;
	}

	public void remove(Instant now) {
		this.removedAt = now;
		this.updatedAt = now;
	}

}
