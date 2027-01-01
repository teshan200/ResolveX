package com.resolvex.ticket.org;

import java.util.UUID;

/** An employee who can be given a ticket right now. */
public record Person(UUID id, String name) {

}
