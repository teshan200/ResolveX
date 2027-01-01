package com.resolvex.ticket.ticket;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.resolvex.ticket.org.Person;

class EmployeePickerTests {

	private static final Instant NOW = Instant.parse("2027-01-01T10:00:00Z");

	private final Person nimal = new Person(UUID.randomUUID(), "Nimal");

	private final Person kamal = new Person(UUID.randomUUID(), "Kamal");

	private final Person sunil = new Person(UUID.randomUUID(), "Sunil");

	/** Everyone who is picked in many tries. */
	private Set<Person> picked(List<Person> candidates, Workload... workloads) {
		Random random = new Random(7);
		Set<Person> picked = new HashSet<>();
		for (int i = 0; i < 200; i++) {
			picked.add(EmployeePicker.pick(candidates, List.of(workloads), random));
		}
		return picked;
	}

	private static Workload has(Person person, long open, int minutesAgo) {
		return new Workload(person.id(), open, NOW.minusSeconds(60L * minutesAgo));
	}

	@Test
	void theLeastBusyPersonGetsItEvenTwiceInARow() {
		assertThat(picked(List.of(this.nimal, this.kamal), has(this.nimal, 3, 10), has(this.kamal, 1, 0)))
			.containsExactly(this.kamal);
	}

	@Test
	void someoneWhoNeverHadATicketHasNoneOpen() {
		assertThat(picked(List.of(this.nimal, this.kamal), has(this.nimal, 1, 10))).containsExactly(this.kamal);
	}

	@Test
	void amongEquallyBusyPeopleAnyoneButThePreviousOneCanGetIt() {
		assertThat(picked(List.of(this.nimal, this.kamal, this.sunil), has(this.nimal, 2, 30), has(this.kamal, 2, 1),
				has(this.sunil, 2, 20)))
			.containsExactlyInAnyOrder(this.nimal, this.sunil);
	}

	@Test
	void whenNobodyHadATicketEveryoneHasAChance() {
		assertThat(picked(List.of(this.nimal, this.kamal, this.sunil)))
			.containsExactlyInAnyOrder(this.nimal, this.kamal, this.sunil);
	}

	@Test
	void theOnlyPersonAlwaysGetsIt() {
		assertThat(picked(List.of(this.nimal), has(this.nimal, 9, 0))).containsExactly(this.nimal);
	}

}
