package com.resolvex.ticket.ticket;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.random.RandomGenerator;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.resolvex.ticket.org.BranchHierarchy;
import com.resolvex.ticket.org.OrgServiceClient;
import com.resolvex.ticket.org.Person;

/**
 * Gives a ticket that has a role but no employee to the least busy person of that role who is not on a break. When
 * the whole role is away, it goes to the nearest level above with someone available. When nobody is, or org-service
 * does not answer, the ticket waits and is tried again.
 */
@Service
public class TicketAssignmentService {

	/** Complaints about the Branch Manager carry this role. They are never given to an employee. */
	static final String TENANT_ADMIN = "Tenant Admin";

	static final Duration TRY_AGAIN_AFTER = Duration.ofMinutes(1);

	private static final Logger log = LoggerFactory.getLogger(TicketAssignmentService.class);

	private final TicketRepository tickets;

	private final TicketAssignmentRepository assignments;

	private final TicketEventRepository events;

	private final OrgServiceClient org;

	private final JdbcTemplate jdbc;

	private final TransactionTemplate transaction;

	private final Clock clock;

	public TicketAssignmentService(TicketRepository tickets, TicketAssignmentRepository assignments,
			TicketEventRepository events, OrgServiceClient org, JdbcTemplate jdbc,
			PlatformTransactionManager transactionManager, Clock clock) {
		this.tickets = tickets;
		this.assignments = assignments;
		this.events = events;
		this.org = org;
		this.jdbc = jdbc;
		this.transaction = new TransactionTemplate(transactionManager);
		this.clock = clock;
	}

	/** The people who can take a ticket, and the level they are at. */
	private record Candidates(List<Role> roles, int level) {

		/** People of one designation. */
		private record Role(String designation, List<Person> people) {
		}

		List<Person> everyone() {
			return this.roles.stream().flatMap((role) -> role.people().stream()).toList();
		}

		String designationOf(Person person) {
			return this.roles.stream()
				.filter((role) -> role.people().contains(person))
				.map(Role::designation)
				.findFirst()
				.orElseThrow();
		}

	}

	/** Never fails the caller: the ticket is already saved, and a later try can still find someone. */
	public void assign(String trackingCode, UUID tenantId) {
		try {
			TicketAssignment waiting = waiting(trackingCode, tenantId);
			if (waiting == null) {
				return;
			}
			UUID branchId = this.tickets.findByTrackingCodeAndTenantId(trackingCode, tenantId)
				.orElseThrow()
				.getBranchId();
			// org-service is asked outside a transaction, so no database connection is held while waiting.
			Candidates candidates = find(tenantId, branchId, waiting);
			if (candidates == null) {
				tryLater(trackingCode, tenantId);
				return;
			}
			this.transaction
				.executeWithoutResult((status) -> give(trackingCode, tenantId, branchId, candidates));
		}
		catch (RuntimeException ex) {
			log.warn("Could not assign ticket {}: {}", trackingCode, ex.getMessage());
			tryLater(trackingCode, tenantId);
		}
	}

	/** Tries again the tickets whose turn has come. */
	public void assignWaiting() {
		this.assignments.findTop50ByNextTryAtLessThanEqualOrderByNextTryAt(this.clock.instant())
			.forEach((waiting) -> assign(waiting.getTrackingCode(), waiting.getTenantId()));
	}

	/** Null when an employee already has the ticket, or none should. */
	private TicketAssignment waiting(String trackingCode, UUID tenantId) {
		return this.assignments.findByTrackingCodeAndTenantIdAndEndedAtIsNull(trackingCode, tenantId)
			.filter((open) -> open.getEmployeeId() == null && open.getNextTryAt() != null)
			.orElse(null);
	}

	private Candidates find(UUID tenantId, UUID branchId, TicketAssignment waiting) {
		List<Person> sameRole = this.org.available(tenantId, branchId, waiting.getDesignation());
		if (!sameRole.isEmpty()) {
			return new Candidates(List.of(new Candidates.Role(waiting.getDesignation(), sameRole)),
					waiting.getLevel());
		}
		List<BranchHierarchy.Level> above = this.org.hierarchy(tenantId, branchId)
			.levels()
			.stream()
			.filter((level) -> level.level() > waiting.getLevel())
			.sorted((a, b) -> Integer.compare(a.level(), b.level()))
			.toList();
		for (BranchHierarchy.Level level : above) {
			List<Candidates.Role> roles = level.designations()
				.stream()
				.map((name) -> new Candidates.Role(name, this.org.available(tenantId, branchId, name)))
				.filter((role) -> !role.people().isEmpty())
				.toList();
			if (!roles.isEmpty()) {
				return new Candidates(roles, level.level());
			}
		}
		return null;
	}

	private void give(String trackingCode, UUID tenantId, UUID branchId, Candidates candidates) {
		// One ticket of a branch at a time, or two arriving together would both go to the same least busy person.
		this.jdbc.query("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", (row) -> {
		}, branchId.toString());
		TicketAssignment waiting = waiting(trackingCode, tenantId);
		if (waiting == null) {
			return;
		}
		List<Person> people = candidates.everyone();
		Person chosen = EmployeePicker.pick(people,
				this.assignments.workloads(tenantId, people.stream().map(Person::id).toList()),
				RandomGenerator.getDefault());
		String designation = candidates.designationOf(chosen);
		Instant now = this.clock.instant();
		waiting.giveTo(chosen.id(), chosen.name(), designation, candidates.level(), now);
		this.assignments.save(waiting);
		Ticket ticket = this.tickets.findByTrackingCodeAndTenantId(trackingCode, tenantId).orElseThrow();
		this.events.save(
				TicketEvent.bySystem(ticket, EventKind.ASSIGNED, chosen.name() + " (" + designation + ")", now));
	}

	private void tryLater(String trackingCode, UUID tenantId) {
		try {
			this.assignments.postpone(trackingCode, tenantId, this.clock.instant().plus(TRY_AGAIN_AFTER));
		}
		catch (RuntimeException ex) {
			log.warn("Could not postpone ticket {}", trackingCode);
		}
	}

}
