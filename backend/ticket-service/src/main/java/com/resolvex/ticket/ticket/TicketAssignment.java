package com.resolvex.ticket.ticket;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A ticket given to one person (or to a designation nobody can take it for yet). Open until {@code endedAt}. */
@Entity
@Table(name = "ticket_assignments")
public class TicketAssignment {

	@Id
	private UUID id;

	@Column(name = "tracking_code", nullable = false, updatable = false)
	private String trackingCode;

	@Column(name = "tenant_id", nullable = false, updatable = false)
	private UUID tenantId;

	@Column(nullable = false, updatable = false)
	private String designation;

	@Column(nullable = false, updatable = false)
	private int level;

	@Column(name = "employee_id")
	private UUID employeeId;

	@Column(name = "employee_name")
	private String employeeName;

	@Column(name = "assigned_at", nullable = false)
	private Instant assignedAt;

	@Column(name = "claimed_at")
	private Instant claimedAt;

	@Column(name = "ended_at")
	private Instant endedAt;

	@Enumerated(EnumType.STRING)
	@Column(name = "end_reason")
	private EndReason endReason;

	protected TicketAssignment() {
	}

	/** @param employeeId null, with {@code employeeName}, when nobody can take it */
	public TicketAssignment(UUID id, Ticket ticket, String designation, int level, UUID employeeId,
			String employeeName, Instant now) {
		this.id = id;
		this.trackingCode = ticket.getTrackingCode();
		this.tenantId = ticket.getTenantId();
		this.designation = designation;
		this.level = level;
		this.employeeId = employeeId;
		this.employeeName = employeeName;
		this.assignedAt = now;
	}

	public UUID getId() {
		return this.id;
	}

	public String getTrackingCode() {
		return this.trackingCode;
	}

	public UUID getTenantId() {
		return this.tenantId;
	}

	public String getDesignation() {
		return this.designation;
	}

	public int getLevel() {
		return this.level;
	}

	public UUID getEmployeeId() {
		return this.employeeId;
	}

	public String getEmployeeName() {
		return this.employeeName;
	}

	public Instant getAssignedAt() {
		return this.assignedAt;
	}

	public Instant getClaimedAt() {
		return this.claimedAt;
	}

	public Instant getEndedAt() {
		return this.endedAt;
	}

	public EndReason getEndReason() {
		return this.endReason;
	}

}
