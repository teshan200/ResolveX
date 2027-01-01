package com.resolvex.ticket.ticket;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Something the SLA workflow still has to be told. Removed once it has been. */
@Entity
@Table(name = "sla_events")
public class SlaEvent {

	/** The wait doubles with every refusal, up to this. It never gives up. */
	private static final Duration LONGEST_WAIT = Duration.ofMinutes(10);

	public enum Kind {

		ASSIGNED, CLAIMED, ENDED

	}

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "tracking_code", nullable = false, updatable = false)
	private String trackingCode;

	@Column(name = "tenant_id", nullable = false, updatable = false)
	private UUID tenantId;

	@Column(name = "assignment_id", nullable = false, updatable = false)
	private UUID assignmentId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false)
	private Kind kind;

	@Column(nullable = false)
	private int attempts;

	@Column(name = "next_try_at", nullable = false)
	private Instant nextTryAt;

	protected SlaEvent() {
	}

	public SlaEvent(TicketAssignment assignment, Kind kind, Instant now) {
		this.trackingCode = assignment.getTrackingCode();
		this.tenantId = assignment.getTenantId();
		this.assignmentId = assignment.getId();
		this.kind = kind;
		this.nextTryAt = now;
	}

	/** 10, 20, 40... seconds after the 1st, 2nd, 3rd refusal. */
	public void refused(Instant now) {
		Duration wait = Duration.ofSeconds(10L << Math.min(this.attempts, 10));
		this.attempts++;
		this.nextTryAt = now.plus((wait.compareTo(LONGEST_WAIT) < 0) ? wait : LONGEST_WAIT);
	}

	public Long getId() {
		return this.id;
	}

	public String getTrackingCode() {
		return this.trackingCode;
	}

	public UUID getTenantId() {
		return this.tenantId;
	}

	public UUID getAssignmentId() {
		return this.assignmentId;
	}

	public Kind getKind() {
		return this.kind;
	}

	public Instant getNextTryAt() {
		return this.nextTryAt;
	}

}
