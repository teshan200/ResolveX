package com.resolvex.ticket.ticket;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;

/** Which deadline passed, and for which assignment of the ticket. */
public record DeadlineBody(@NotNull(message = "The assignment is required") UUID assignmentId,
		@NotNull(message = "Say which deadline passed") TicketEscalationService.Missed missed) {

}
