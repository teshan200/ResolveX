package com.resolvex.ticket.ticket;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Predicate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.resolvex.ticket.common.ApiException;
import com.resolvex.ticket.org.Person;

/**
 * Moves a ticket from the person who has it to the nearest level above with someone available. The ticket never goes
 * without an owner: when nobody can take over, it stays where it is.
 */
@Service
public class TicketEscalationService {

	private static final Logger log = LoggerFactory.getLogger(TicketEscalationService.class);

	private final TicketRepository tickets;

	private final TicketAssignmentRepository assignments;

	private final TicketEventRepository events;

	private final CandidateFinder finder;

	private final EmployeeChooser chooser;

	private final SlaDeadlineService deadlines;

	private final TransactionTemplate transaction;

	private final Clock clock;

	TicketEscalationService(TicketRepository tickets, TicketAssignmentRepository assignments,
			TicketEventRepository events, CandidateFinder finder, EmployeeChooser chooser,
			SlaDeadlineService deadlines, PlatformTransactionManager transactionManager, Clock clock) {
		this.tickets = tickets;
		this.assignments = assignments;
		this.events = events;
		this.finder = finder;
		this.chooser = chooser;
		this.deadlines = deadlines;
		this.transaction = new TransactionTemplate(transactionManager);
		this.clock = clock;
	}

	/** Which deadline passed. */
	public enum Missed {

		CLAIM("Not claimed in time"), RESOLVE("Not resolved in time");

		private final String note;

		Missed(String note) {
			this.note = note;
		}

	}

	public enum Outcome {

		/** Someone at a higher level has it now. */
		ESCALATED,
		/** The deadline no longer matters: the ticket was claimed, resolved or moved on in the meantime. */
		NOT_NEEDED,
		/** There are levels above, but nobody there is available. It can be tried again later. */
		NOBODY_AVAILABLE,
		/** There is no level above. It stays with this person, overdue. */
		AT_THE_TOP

	}

	/** @param assignmentId who has the ticket now: the next person after an escalation; null once it is resolved */
	public record Result(Outcome outcome, UUID assignmentId) {
	}

	/**
	 * A deadline passed. 404 when the company has no such ticket; 503 when org-service cannot answer.
	 *
	 * @param assignmentId the assignment the deadline was for, so that a late or repeated call changes nothing
	 */
	public Result deadlinePassed(UUID tenantId, String trackingCode, UUID assignmentId, Missed missed) {
		return escalate(tenantId, trackingCode, (current) -> stillMissed(current, assignmentId, missed),
				(ticket, now) -> TicketEvent.bySystem(ticket, EventKind.ESCALATED, missed.note, now));
	}

	/**
	 * The employee who claimed it cannot resolve it. Same errors as for a deadline.
	 *
	 * @param assignmentId the assignment they have it by
	 */
	Result handOver(UUID tenantId, String trackingCode, UUID assignmentId, Person me, String note) {
		return escalate(tenantId, trackingCode,
				(current) -> isStill(current, assignmentId) && current.getClaimedAt() != null,
				(ticket, now) -> TicketEvent.by(me.id(), me.name(), ticket, EventKind.ESCALATED, note, now));
	}

	/**
	 * @param applies whether the ticket should still be escalated, given who has it now
	 * @param event the line of history that says why
	 */
	private Result escalate(UUID tenantId, String trackingCode, Predicate<TicketAssignment> applies,
			BiFunction<Ticket, Instant, TicketEvent> event) {
		Ticket ticket = this.tickets.findByTrackingCodeAndTenantId(trackingCode, tenantId)
			.orElseThrow(() -> ApiException.notFound("Ticket not found"));
		TicketAssignment current = current(ticket);
		if (!applies.test(current)) {
			return new Result(Outcome.NOT_NEEDED, idOf(current));
		}
		CandidateFinder.Above above;
		try {
			above = this.finder.above(ticket, current.getDesignation(), current.getLevel());
		}
		catch (RuntimeException ex) {
			log.warn("Could not look for someone above for ticket {}: {}", trackingCode, ex.getMessage());
			throw ApiException.serviceUnavailable("The next person cannot be found right now");
		}
		if (above.candidates() == null) {
			return new Result(above.atTheTop() ? Outcome.AT_THE_TOP : Outcome.NOBODY_AVAILABLE,
					current.getId());
		}
		Result result = this.transaction.execute((status) -> move(ticket, applies, event, above.candidates()));
		if (result.outcome() == Outcome.ESCALATED) {
			this.deadlines.start(trackingCode, tenantId);
		}
		return result;
	}

	private Result move(Ticket seen, Predicate<TicketAssignment> applies,
			BiFunction<Ticket, Instant, TicketEvent> event, Candidates candidates) {
		this.chooser.waitForTurn(seen.getBranchId());
		// Locked and read again: it may have been claimed or resolved while the next person was looked up.
		Ticket ticket = this.tickets.lock(seen.getTrackingCode(), seen.getTenantId()).orElseThrow();
		TicketAssignment current = current(ticket);
		if (!applies.test(current)) {
			return new Result(Outcome.NOT_NEEDED, idOf(current));
		}
		Instant now = this.clock.instant();
		Person next = this.chooser.choose(ticket.getTenantId(), candidates);
		String designation = candidates.designationOf(next);
		current.end(EndReason.ESCALATED, now);
		// Written at once: the database refuses a second open assignment.
		this.assignments.saveAndFlush(current);
		this.deadlines.ended(current);
		TicketAssignment given = this.assignments.save(new TicketAssignment(UUID.randomUUID(), ticket, designation,
				candidates.level(), next.id(), next.name(), now));
		ticket.moveTo(TicketStatus.ASSIGNED);
		this.events.save(event.apply(ticket, now));
		this.events.save(
				TicketEvent.bySystem(ticket, EventKind.ASSIGNED, next.name() + " (" + designation + ")", now));
		return new Result(Outcome.ESCALATED, given.getId());
	}

	/** Null once the ticket is resolved. */
	private TicketAssignment current(Ticket ticket) {
		return this.assignments
			.findByTrackingCodeAndTenantIdAndEndedAtIsNull(ticket.getTrackingCode(), ticket.getTenantId())
			.orElse(null);
	}

	private static UUID idOf(TicketAssignment assignment) {
		return (assignment != null) ? assignment.getId() : null;
	}

	private static boolean stillMissed(TicketAssignment current, UUID assignmentId, Missed missed) {
		return isStill(current, assignmentId) && (missed == Missed.RESOLVE || current.getClaimedAt() == null);
	}

	/** Whether an employee still has the ticket by this assignment. */
	private static boolean isStill(TicketAssignment current, UUID assignmentId) {
		return current != null && current.getId().equals(assignmentId) && current.getEmployeeId() != null;
	}

}
