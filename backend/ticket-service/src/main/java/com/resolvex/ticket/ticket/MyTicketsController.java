package com.resolvex.ticket.ticket;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.resolvex.ticket.security.TicketAuthenticationToken;

/** The signed-in staff member's own tickets, for the mobile app. Only staff reach this (see SecurityConfig). */
@RestController
@RequestMapping("/api/v1/my-tickets")
class MyTicketsController {

	private final MyTicketsService service;

	MyTicketsController(MyTicketsService service) {
		this.service = service;
	}

	@GetMapping
	MyTickets.TicketList list(TicketAuthenticationToken caller) {
		return this.service.list(caller.getPrincipal().tenantId(), caller.getCredentials().getTokenValue());
	}

	@GetMapping("/{trackingCode}")
	MyTickets.Detail open(TicketAuthenticationToken caller, @PathVariable String trackingCode) {
		return this.service.open(caller.getPrincipal().tenantId(), caller.getCredentials().getTokenValue(),
				trackingCode);
	}

}
