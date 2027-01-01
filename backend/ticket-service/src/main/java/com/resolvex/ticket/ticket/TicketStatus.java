package com.resolvex.ticket.ticket;

/** Where a ticket stands. ASSIGNED means it is waiting to be claimed, also right after an escalation. */
public enum TicketStatus {

	ASSIGNED, CLAIMED, IN_PROGRESS, RESOLVED

}
