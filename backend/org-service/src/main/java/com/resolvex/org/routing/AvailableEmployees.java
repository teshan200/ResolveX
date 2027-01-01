package com.resolvex.org.routing;

import java.util.List;
import java.util.UUID;

/** Who can be given a complaint right now. No contact details: the caller only needs to assign and to show a name. */
public record AvailableEmployees(List<Person> employees) {

	public record Person(UUID id, String name) {
	}

}
