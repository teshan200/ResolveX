package com.resolvex.ticket.ticket;

import java.util.List;

import com.resolvex.ticket.org.Person;

/** The available people of one level who can take a ticket, by designation. Never empty. */
record Candidates(List<Role> roles, int level) {

	/** The available people of one designation, at least one. */
	record Role(String designation, List<Person> people) {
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
