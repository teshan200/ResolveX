package com.resolvex.ticket.ticket;

import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Internal: how feedback-service turns a complaint into a ticket. */
@RestController
public class InternalTicketController {

	private final TicketCreationService creation;

	public InternalTicketController(TicketCreationService creation) {
		this.creation = creation;
	}

	/** 201 for a new ticket, 200 when this complaint already has one, so it is safe to send again. */
	@PostMapping("/internal/v1/tenants/{tenantId}/tickets")
	public ResponseEntity<Created> create(@PathVariable UUID tenantId, @Valid @RequestBody NewTicketBody body) {
		boolean isNew = this.creation.create(tenantId, body);
		return ResponseEntity.status(isNew ? HttpStatus.CREATED : HttpStatus.OK)
			.body(new Created(body.trackingCode()));
	}

	public record Created(String trackingCode) {
	}

}
