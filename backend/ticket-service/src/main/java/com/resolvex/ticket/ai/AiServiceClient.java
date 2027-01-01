package com.resolvex.ticket.ai;

import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/** Asks ai-service which role a complaint fits best. Only the customer's words and role names are sent. */
public class AiServiceClient {

	private final RestClient client;

	private final String internalApiKey;

	AiServiceClient(RestClient client, String internalApiKey) {
		this.client = client;
		this.internalApiKey = internalApiKey;
	}

	/**
	 * Chooses between the roles of one level, for a complaint that comes from a lower one. Throws a runtime exception
	 * when ai-service cannot answer.
	 */
	public String chooseNext(String text, String fromDesignation, int fromLevel, int level, List<String> roles) {
		Choice choice = this.client.post()
			.uri("/internal/v1/escalation")
			.header("X-Internal-Key", this.internalApiKey)
			.contentType(MediaType.APPLICATION_JSON)
			.body(new Question(text, fromDesignation, fromLevel, List.of(new Level(level, roles))))
			.retrieve()
			.body(Choice.class);
		if (choice == null || choice.designation() == null) {
			throw new IllegalStateException("ai-service did not choose a role");
		}
		return choice.designation();
	}

	private record Question(String text, String fromDesignation, int fromLevel, List<Level> levels) {
	}

	private record Level(int level, List<String> designations) {
	}

	private record Choice(String designation) {
	}

}
