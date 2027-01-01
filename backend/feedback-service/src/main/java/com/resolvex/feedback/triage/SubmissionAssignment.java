package com.resolvex.feedback.triage;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Who a complaint was given to. */
@Entity
@Table(name = "submission_assignments")
public class SubmissionAssignment {

	@Id
	@Column(name = "submission_id")
	private UUID submissionId;

	@Column(name = "tenant_id", nullable = false, updatable = false)
	private UUID tenantId;

	@Column(nullable = false)
	private String designation;

	@Column(name = "assigned_level", nullable = false)
	private int assignedLevel;

	@Column(nullable = false)
	private boolean unfilled;

	@Column(name = "accused_designation")
	private String accusedDesignation;

	@Column(name = "against_branch_manager", nullable = false)
	private boolean againstBranchManager;

	@Column(name = "assigned_at", nullable = false, updatable = false)
	private Instant assignedAt;

	@Column(name = "ticket_created_at")
	private Instant ticketCreatedAt;

	protected SubmissionAssignment() {
	}

	public SubmissionAssignment(UUID submissionId, UUID tenantId, String designation, int assignedLevel,
			boolean unfilled, String accusedDesignation, boolean againstBranchManager, Instant assignedAt) {
		this.submissionId = submissionId;
		this.tenantId = tenantId;
		this.designation = designation;
		this.assignedLevel = assignedLevel;
		this.unfilled = unfilled;
		this.accusedDesignation = accusedDesignation;
		this.againstBranchManager = againstBranchManager;
		this.assignedAt = assignedAt;
	}

	/** ticket-service has the ticket now. */
	public void ticketCreated(Instant now) {
		this.ticketCreatedAt = now;
	}

	public UUID getSubmissionId() {
		return this.submissionId;
	}

	public UUID getTenantId() {
		return this.tenantId;
	}

	public String getDesignation() {
		return this.designation;
	}

	public int getAssignedLevel() {
		return this.assignedLevel;
	}

	public boolean isUnfilled() {
		return this.unfilled;
	}

	public String getAccusedDesignation() {
		return this.accusedDesignation;
	}

	public boolean isAgainstBranchManager() {
		return this.againstBranchManager;
	}

	public Instant getAssignedAt() {
		return this.assignedAt;
	}

	/** Null while the complaint has no ticket yet. */
	public Instant getTicketCreatedAt() {
		return this.ticketCreatedAt;
	}

}
