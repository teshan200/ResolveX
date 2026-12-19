package com.resolvex.org.mybreak;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One break asked for by a staff member. The decision columns are written by the Branch Manager's side. */
@Entity
@Table(name = "break_requests")
public class BreakRequest {

	@Id
	private UUID id;

	@Column(name = "tenant_id", nullable = false, updatable = false)
	private UUID tenantId;

	@Column(name = "employee_id", nullable = false, updatable = false)
	private UUID employeeId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private BreakStatus status;

	@Column(name = "requested_at", nullable = false, updatable = false)
	private Instant requestedAt;

	@Column(name = "decided_at")
	private Instant decidedAt;

	@Column(name = "decided_by")
	private UUID decidedBy;

	@Column(name = "return_at")
	private Instant returnAt;

	@Column(name = "ended_at")
	private Instant endedAt;

	protected BreakRequest() {
	}

	public BreakRequest(UUID id, UUID tenantId, UUID employeeId, Instant now) {
		this.id = id;
		this.tenantId = tenantId;
		this.employeeId = employeeId;
		this.status = BreakStatus.PENDING;
		this.requestedAt = now;
	}

	public BreakStatus getStatus() {
		return this.status;
	}

	public Instant getRequestedAt() {
		return this.requestedAt;
	}

	public Instant getReturnAt() {
		return this.returnAt;
	}

}
