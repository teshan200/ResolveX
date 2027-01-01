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

	@Column(nullable = false)
	private String designation;

	@Column(nullable = false)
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

	@Column(name = "next_try_at")
	private Instant nextTryAt;

	@Column(name = "claim_due_at")
	private Instant claimDueAt;

	@Column(name = "resolve_due_at")
	private Instant resolveDueAt;

	@Column(name = "warn_at_percent")
	private Integer warnAtPercent;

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

	/** Nobody has it yet; look for someone at the given time. */
	public void tryAt(Instant next) {
		this.nextTryAt = next;
	}

	/** Someone was found, perhaps at a higher level than asked for. Their time to claim it starts now. */
	public void giveTo(UUID employeeId, String employeeName, String designation, int level, Instant now) {
		this.employeeId = employeeId;
		this.employeeName = employeeName;
		this.designation = designation;
		this.level = level;
		this.assignedAt = now;
		this.nextTryAt = null;
	}

	public void dueBy(Instant claim, Instant resolve, int warnAtPercent) {
		this.claimDueAt = claim;
		this.resolveDueAt = resolve;
		this.warnAtPercent = warnAtPercent;
	}

	public void claim(Instant now) {
		this.claimedAt = now;
	}

	/** It is no longer with them. */
	public void end(EndReason reason, Instant now) {
		this.endedAt = now;
		this.endReason = reason;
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

	public Instant getNextTryAt() {
		return this.nextTryAt;
	}

	/** Null until the company's SLA policy is known. */
	public Instant getClaimDueAt() {
		return this.claimDueAt;
	}

	public Instant getResolveDueAt() {
		return this.resolveDueAt;
	}

	public Integer getWarnAtPercent() {
		return this.warnAtPercent;
	}

}
