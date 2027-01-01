package com.resolvex.ticket.ticket;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** One complaint being dealt with. Its tracking code is its only identifier. Belongs to exactly one tenant. */
@Entity
@Table(name = "tickets")
public class Ticket {

	@Id
	@Column(name = "tracking_code")
	private String trackingCode;

	@Column(name = "tenant_id", nullable = false, updatable = false)
	private UUID tenantId;

	@Column(name = "branch_id", nullable = false, updatable = false)
	private UUID branchId;

	@Column(name = "branch_name", nullable = false, updatable = false)
	private String branchName;

	@Column(name = "service_point", updatable = false)
	private String servicePoint;

	@Column(nullable = false, updatable = false)
	private String description;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private Priority priority;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private TicketStatus status;

	@Column(name = "accused_designation", updatable = false)
	private String accusedDesignation;

	@Column(name = "against_branch_manager", nullable = false, updatable = false)
	private boolean againstBranchManager;

	@Column(name = "needs_review", nullable = false)
	private boolean needsReview;

	@Column(updatable = false)
	private Double confidence;

	@Column(name = "submitted_at", nullable = false, updatable = false)
	private Instant submittedAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "resolved_at")
	private Instant resolvedAt;

	/** Null until it is saved, which is also how a new ticket is told from an existing one. */
	@Version
	private Long version;

	protected Ticket() {
	}

	public Ticket(String trackingCode, UUID tenantId, Place place, String description, Priority priority,
			Findings findings, Instant submittedAt, Instant now) {
		this.trackingCode = trackingCode;
		this.tenantId = tenantId;
		this.branchId = place.branchId();
		this.branchName = place.branchName();
		this.servicePoint = place.servicePoint();
		this.description = description;
		this.priority = priority;
		this.status = TicketStatus.ASSIGNED;
		this.accusedDesignation = findings.accusedDesignation();
		this.againstBranchManager = findings.againstBranchManager();
		this.needsReview = findings.needsReview();
		this.confidence = findings.confidence();
		this.submittedAt = submittedAt;
		this.createdAt = now;
	}

	public void moveTo(TicketStatus next) {
		this.status = next;
	}

	public void resolve(Instant now) {
		this.status = TicketStatus.RESOLVED;
		this.resolvedAt = now;
	}

	/** Where the customer was. {@code servicePoint} may be null. */
	public record Place(UUID branchId, String branchName, String servicePoint) {
	}

	/** What triage found out. {@code confidence} is null when no model was asked. */
	public record Findings(String accusedDesignation, boolean againstBranchManager, boolean needsReview,
			Double confidence) {
	}

	public String getTrackingCode() {
		return this.trackingCode;
	}

	public UUID getTenantId() {
		return this.tenantId;
	}

	public UUID getBranchId() {
		return this.branchId;
	}

	public String getBranchName() {
		return this.branchName;
	}

	public String getServicePoint() {
		return this.servicePoint;
	}

	public String getDescription() {
		return this.description;
	}

	public Priority getPriority() {
		return this.priority;
	}

	public TicketStatus getStatus() {
		return this.status;
	}

	public String getAccusedDesignation() {
		return this.accusedDesignation;
	}

	public boolean isAgainstBranchManager() {
		return this.againstBranchManager;
	}

	public boolean isNeedsReview() {
		return this.needsReview;
	}

	public Double getConfidence() {
		return this.confidence;
	}

	public Instant getSubmittedAt() {
		return this.submittedAt;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

	public Instant getResolvedAt() {
		return this.resolvedAt;
	}

}
