package com.resolvex.ticket.ticket;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

import com.resolvex.ticket.org.Person;

/**
 * Picks who gets a ticket: the person with the fewest open ones. When several have equally few, one of them is
 * picked at random, but not the person who got the previous ticket, so it is never the same one twice in a row.
 */
final class EmployeePicker {

	private EmployeePicker() {
	}

	/**
	 * @param candidates the people who can take it, at least one
	 * @param workloads what is known about them; someone who never had a ticket is missing here
	 */
	static Person pick(List<Person> candidates, List<Workload> workloads, RandomGenerator random) {
		Map<UUID, Workload> byEmployee = workloads.stream()
			.collect(Collectors.toMap(Workload::employeeId, Function.identity()));
		long fewest = candidates.stream().mapToLong((person) -> open(person, byEmployee)).min().orElseThrow();
		List<Person> leastBusy = candidates.stream()
			.filter((person) -> open(person, byEmployee) == fewest)
			.toList();
		if (leastBusy.size() == 1) {
			return leastBusy.getFirst();
		}
		UUID previous = workloads.stream()
			.max(Comparator.comparing(Workload::lastAssignedAt))
			.map(Workload::employeeId)
			.orElse(null);
		List<Person> others = leastBusy.stream().filter((person) -> !person.id().equals(previous)).toList();
		return others.get(random.nextInt(others.size()));
	}

	private static long open(Person person, Map<UUID, Workload> byEmployee) {
		Workload workload = byEmployee.get(person.id());
		return (workload != null) ? workload.open() : 0;
	}

}
