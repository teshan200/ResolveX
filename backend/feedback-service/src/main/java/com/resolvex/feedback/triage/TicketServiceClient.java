package com.resolvex.feedback.triage;

import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/** Asks ticket-service to make the ticket of a complaint, which gives it to an employee. */
public class TicketServiceClient {

	private final RestClient client;

	private final String internalApiKey;

	TicketServiceClient(RestClient client, String internalApiKey) {
		this.client = client;
		this.internalApiKey = internalApiKey;
	}

	/** Safe to repeat: ticket-service makes one ticket per tracking code. Throws when it could not be made now. */
	public void create(UUID tenantId, NewTicket ticket) {
		this.client.post()
			.uri("/internal/v1/tenants/{tenantId}/tickets", tenantId)
			.header(RoutingClient.KEY_HEADER, this.internalApiKey)
			.contentType(MediaType.APPLICATION_JSON)
			.body(ticket)
			.retrieve()
			.toBodilessEntity();
	}

}
