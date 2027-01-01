package com.resolvex.ticket.ticket;

import java.time.Instant;
import java.util.UUID;

/** How many tickets an employee has open, and when they were last given one. */
public record Workload(UUID employeeId, long open, Instant lastAssignedAt) {

}
