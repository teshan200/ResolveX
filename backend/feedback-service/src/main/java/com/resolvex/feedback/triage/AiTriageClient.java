package com.resolvex.feedback.triage;

import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/** Asks ai-service what a feedback is. Only the written words and designation names are sent. */
public class AiTriageClient {

	private final RestClient client;

	private final String internalApiKey;

	AiTriageClient(RestClient client, String internalApiKey) {
		this.client = client;
		this.internalApiKey = internalApiKey;
	}

	public TriageResult classify(String text, List<RoutingHierarchy.Level> levels) {
		TriageResult result;
		try {
			result = this.client.post()
				.uri("/internal/v1/triage")
				.header(RoutingClient.KEY_HEADER, this.internalApiKey)
				.contentType(MediaType.APPLICATION_JSON)
				.body(new Request(text, levels))
				.retrieve()
				.body(TriageResult.class);
		}
		catch (RuntimeException ex) {
			// The customer's words are never put into the message.
			throw new TriageUnavailableException("ai-service could not classify the feedback", ex);
		}
		if (result == null || result.sentiment() == null) {
			throw new TriageUnavailableException("ai-service gave no result");
		}
		if (result.sentiment() == Sentiment.COMPLAINT && (result.assignedDesignation() == null
				|| result.assignedLevel() == null || result.priority() == null)) {
			throw new TriageUnavailableException("ai-service gave an incomplete result");
		}
		return result;
	}

	private record Request(String text, List<RoutingHierarchy.Level> levels) {
	}

}
