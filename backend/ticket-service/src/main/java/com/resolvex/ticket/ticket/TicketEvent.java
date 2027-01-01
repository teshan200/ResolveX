package com.resolvex.ticket.ticket;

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

/** One line of a ticket's history. Never changed once written. */
@Entity
@Table(name = "ticket_events")
public class TicketEvent {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "tracking_code", nullable = false, updatable = false)
	private String trackingCode;

	@Column(name = "tenant_id", nullable = false, updatable = false)
	private UUID tenantId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false)
	private EventKind kind;

	@Column(name = "actor_id", updatable = false)
	private UUID actorId;

	@Column(name = "actor_name", updatable = false)
	private String actorName;

	@Column(updatable = false)
	private String note;

	@Column(name = "happened_at", nullable = false, updatable = false)
	private Instant happenedAt;

	protected TicketEvent() {
	}

	private TicketEvent(Ticket ticket, EventKind kind, UUID actorId, String actorName, String note, Instant now) {
		this.trackingCode = ticket.getTrackingCode();
		this.tenantId = ticket.getTenantId();
		this.kind = kind;
		this.actorId = actorId;
		this.actorName = actorName;
		this.note = note;
		this.happenedAt = now;
	}

	/** Something the system did on its own. */
	public static TicketEvent bySystem(Ticket ticket, EventKind kind, String note, Instant now) {
		return new TicketEvent(ticket, kind, null, null, note, now);
	}

	/** Something an employee did. */
	public static TicketEvent by(UUID employeeId, String employeeName, Ticket ticket, EventKind kind, String note,
			Instant now) {
		return new TicketEvent(ticket, kind, employeeId, employeeName, note, now);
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

	public EventKind getKind() {
		return this.kind;
	}

	public UUID getActorId() {
		return this.actorId;
	}

	public String getActorName() {
		return this.actorName;
	}

	public String getNote() {
		return this.note;
	}

	public Instant getHappenedAt() {
		return this.happenedAt;
	}

}
