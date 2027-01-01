package com.resolvex.ticket.sla;

import java.time.Instant;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Tells the SLA workflow, which runs the timers, what happened to a ticket. */
@Component
public class SlaWorkflowClient {

	private final RestClient client;

	private final String internalApiKey;

	public SlaWorkflowClient(RestClient.Builder builder, @Value("${resolvex.sla-workflow.base-url}") String baseUrl,
			@Value("${resolvex.internal.api-key}") String internalApiKey) {
		this.client = builder.baseUrl(baseUrl).build();
		this.internalApiKey = internalApiKey;
	}

	/**
	 * @param kind ASSIGNED starts the timers of an assignment, CLAIMED ends its first one, ENDED ends them all
	 */
	public record Message(String kind, UUID assignmentId, Instant claimDueAt, Instant resolveDueAt) {
	}

	/** Returns once the workflow has it. Throws a runtime exception otherwise; the message may then be sent again. */
	public void send(UUID tenantId, String trackingCode, Message message) {
		this.client.post()
			.uri("/internal/v1/tenants/{tenantId}/tickets/{trackingCode}/sla-events", tenantId, trackingCode)
			.header("X-Internal-Key", this.internalApiKey)
			.contentType(MediaType.APPLICATION_JSON)
			.body(message)
			.retrieve()
			.toBodilessEntity();
	}

}
