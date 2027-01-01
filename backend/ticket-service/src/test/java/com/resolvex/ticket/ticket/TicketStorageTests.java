package com.resolvex.ticket.ticket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;

/** The ticket tables against the real schema. Each test rolls back. */
@SpringBootTest
@Transactional
class TicketStorageTests {

	private static final String CODE = "RX-7K4M9Q2X";

	private static final Instant NOW = Instant.parse("2027-01-01T10:00:00Z");

	private final UUID tenant = UUID.randomUUID();

	private Ticket ticket;

	@Autowired
	private TicketRepository tickets;

	@Autowired
	private TicketAssignmentRepository assignments;

	@Autowired
	private TicketEventRepository events;

	@Autowired
	private EntityManager entityManager;

	@Autowired
	private JdbcTemplate jdbc;

	@BeforeEach
	void aTicket() {
		this.ticket = this.tickets.saveAndFlush(ticket(CODE));
	}

	private Ticket ticket(String code) {
		return new Ticket(code, this.tenant, new Ticket.Place(UUID.randomUUID(), "Kalutara", "Table 7"),
				"Your feedback: The soup was cold", Priority.HIGH, new Ticket.Findings("Waiter / Waitress", false,
						false, 0.8), NOW.minusSeconds(60), NOW);
	}

	private TicketAssignment give(String designation, int level, UUID employee) {
		return this.assignments.saveAndFlush(new TicketAssignment(UUID.randomUUID(), this.ticket, designation, level,
				employee, (employee != null) ? "Nimal Perera" : null, NOW));
	}

	@Test
	void aTicketIsReadBackByItsTrackingCode() {
		this.entityManager.clear();

		Ticket read = this.tickets.findByTrackingCodeAndTenantId(CODE, this.tenant).orElseThrow();

		assertThat(read.getStatus()).isEqualTo(TicketStatus.ASSIGNED);
		assertThat(read.getPriority()).isEqualTo(Priority.HIGH);
		assertThat(read.getServicePoint()).isEqualTo("Table 7");
		assertThat(read.getAccusedDesignation()).isEqualTo("Waiter / Waitress");
		assertThat(read.getSubmittedAt()).isEqualTo(NOW.minusSeconds(60));
	}

	@Test
	void anotherCompanyDoesNotFindIt() {
		give("Head Waiter", 2, UUID.randomUUID());
		UUID stranger = UUID.randomUUID();

		assertThat(this.tickets.findByTrackingCodeAndTenantId(CODE, stranger)).isEmpty();
		assertThat(this.assignments.findByTrackingCodeAndTenantIdAndEndedAtIsNull(CODE, stranger)).isEmpty();
	}

	@Test
	void aTrackingCodeMakesOneTicketOnly() {
		this.entityManager.clear();

		assertThatThrownBy(() -> this.tickets.saveAndFlush(ticket(CODE)))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void somethingThatIsNotATrackingCodeIsRefused() {
		assertThatThrownBy(() -> this.tickets.saveAndFlush(ticket("#1042")))
			.isInstanceOf(DataIntegrityViolationException.class)
			// The error is logged, so it must not repeat what the customer wrote.
			.hasMessageContaining("ck_tickets_tracking_code")
			.hasMessageNotContaining("soup");
	}

	@Test
	void aTicketIsWithOnePersonAtATime() {
		TicketAssignment first = give("Waiter / Waitress", 1, UUID.randomUUID());
		this.jdbc.update("UPDATE ticket_assignments SET ended_at = now(), end_reason = 'ESCALATED' WHERE id = ?",
				first.getId());
		TicketAssignment second = give("Head Waiter", 2, UUID.randomUUID());

		assertThat(this.assignments.findByTrackingCodeAndTenantIdAndEndedAtIsNull(CODE, this.tenant))
			.hasValueSatisfying((open) -> assertThat(open.getId()).isEqualTo(second.getId()));
		assertThatThrownBy(() -> give("Floor Supervisor", 3, UUID.randomUUID()))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void aTicketCanWaitForADesignationNobodyHolds() {
		TicketAssignment waiting = give("Branch Manager", 4, null);

		assertThat(waiting.getEmployeeId()).isNull();
		assertThatThrownBy(() -> this.jdbc.update("UPDATE ticket_assignments SET claimed_at = now() WHERE id = ?",
				waiting.getId()))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void anAssignmentCannotMixCompanies() {
		assertThatThrownBy(() -> this.jdbc.update(
				"INSERT INTO ticket_assignments (id, tracking_code, tenant_id, designation, level, assigned_at)"
						+ " VALUES (?, ?, ?, 'Head Waiter', 2, now())",
				UUID.randomUUID(), CODE, UUID.randomUUID()))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void theHistoryIsReadNewestFirst() {
		UUID nimal = UUID.randomUUID();
		this.events.saveAndFlush(TicketEvent.bySystem(this.ticket, EventKind.CREATED, null, NOW));
		this.events.saveAndFlush(
				TicketEvent.by(nimal, "Nimal Perera", this.ticket, EventKind.PROGRESS, "Soup replaced", NOW));

		assertThat(this.events.findByTrackingCodeAndTenantIdOrderByIdDesc(CODE, this.tenant))
			.extracting(TicketEvent::getKind, TicketEvent::getActorId, TicketEvent::getNote)
			.containsExactly(tuple(EventKind.PROGRESS, nimal, "Soup replaced"),
					tuple(EventKind.CREATED, null, null));
	}

}
