package com.resolvex.ticket.ticket;

import java.util.List;
import java.util.UUID;
import java.util.random.RandomGenerator;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.resolvex.ticket.org.Person;

/** Chooses one of the candidates by how busy they are. Used inside the transaction that gives them the ticket. */
@Component
class EmployeeChooser {

	private final TicketAssignmentRepository assignments;

	private final JdbcTemplate jdbc;

	EmployeeChooser(TicketAssignmentRepository assignments, JdbcTemplate jdbc) {
		this.assignments = assignments;
		this.jdbc = jdbc;
	}

	/**
	 * Lets one ticket of a branch be given at a time, until the transaction ends. Otherwise two arriving together
	 * would both go to the same least busy person. Always taken before the lock on a ticket.
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void waitForTurn(UUID branchId) {
		this.jdbc.query("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", (row) -> {
		}, branchId.toString());
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public Person choose(UUID tenantId, Candidates candidates) {
		List<Person> people = candidates.everyone();
		return EmployeePicker.pick(people,
				this.assignments.workloads(tenantId, people.stream().map(Person::id).toList()),
				RandomGenerator.getDefault());
	}

}
