package com.resolvex.ticket.ticket;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.resolvex.ticket.security.TicketAuthenticationToken;

/** The signed-in staff member's own tickets, for the mobile app. Only staff reach this (see SecurityConfig). */
@RestController
@RequestMapping("/api/v1/my-tickets")
class MyTicketsController {

	private final MyTicketsService service;

	private final TicketWorkService work;

	MyTicketsController(MyTicketsService service, TicketWorkService work) {
		this.service = service;
		this.work = work;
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

	/** Every change answers the ticket as it stands afterwards. 409 when it can no longer be made. */
	@PostMapping("/{trackingCode}/claim")
	MyTickets.Detail claim(TicketAuthenticationToken caller, @PathVariable String trackingCode) {
		return this.work.claim(caller.getPrincipal().tenantId(), caller.getCredentials().getTokenValue(),
				trackingCode);
	}

	@PostMapping("/{trackingCode}/progress")
	MyTickets.Detail progress(TicketAuthenticationToken caller, @PathVariable String trackingCode,
			@Valid @RequestBody MyTicketRequests.Progress body) {
		return this.work.progress(caller.getPrincipal().tenantId(), caller.getCredentials().getTokenValue(),
				trackingCode, body);
	}

	@PostMapping("/{trackingCode}/escalate")
	MyTickets.Detail escalate(TicketAuthenticationToken caller, @PathVariable String trackingCode,
			@Valid @RequestBody MyTicketRequests.Escalation body) {
		return this.work.escalate(caller.getPrincipal().tenantId(), caller.getCredentials().getTokenValue(),
				trackingCode, body);
	}

	@PostMapping("/{trackingCode}/resolve")
	MyTickets.Detail resolve(TicketAuthenticationToken caller, @PathVariable String trackingCode,
			@Valid @RequestBody MyTicketRequests.Resolution body) {
		return this.work.resolve(caller.getPrincipal().tenantId(), caller.getCredentials().getTokenValue(),
				trackingCode, body);
	}

}
