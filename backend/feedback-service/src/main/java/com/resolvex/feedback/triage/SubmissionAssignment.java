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

	@Column(name = "ticket_attempts", nullable = false)
	private int ticketAttempts;

	@Column(name = "ticket_next_attempt_at")
	private Instant ticketNextAttemptAt;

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
		this.ticketNextAttemptAt = assignedAt.plus(SubmissionTriage.FIRST_RETRY);
	}

	/** ticket-service has the ticket now. */
	public void ticketCreated(Instant now) {
		this.ticketCreatedAt = now;
		this.ticketNextAttemptAt = null;
	}

	/** The ticket could not be made; try again at the given time. */
	public void retryTicketAt(Instant next) {
		this.ticketAttempts++;
		this.ticketNextAttemptAt = next;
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

	public int getTicketAttempts() {
		return this.ticketAttempts;
	}

	/** Null once the complaint has its ticket. */
	public Instant getTicketNextAttemptAt() {
		return this.ticketNextAttemptAt;
	}

}
