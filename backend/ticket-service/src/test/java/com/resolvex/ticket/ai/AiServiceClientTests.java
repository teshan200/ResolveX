package com.resolvex.ticket.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class AiServiceClientTests {

	private final RestClient.Builder builder = RestClient.builder().baseUrl("http://ai");

	private final MockRestServiceServer server = MockRestServiceServer.bindTo(this.builder).build();

	private final AiServiceClient client = new AiServiceClient(this.builder.build(), "the-key");

	private String choose() {
		return this.client.chooseNext("Cold soup", "Waiter", 1, 2, List.of("Head Waiter", "Head Chef"));
	}

	@Test
	void sendsTheWordsAndTheRolesOfTheNextLevel() {
		this.server.expect(requestTo("http://ai/internal/v1/escalation"))
			.andExpect(header("X-Internal-Key", "the-key"))
			.andExpect(content().json("""
					{"text":"Cold soup","fromDesignation":"Waiter","fromLevel":1,
					 "levels":[{"level":2,"designations":["Head Waiter","Head Chef"]}]}
					"""))
			.andRespond(withSuccess("{\"designation\":\"Head Chef\",\"level\":2,\"confidence\":0.9}",
					MediaType.APPLICATION_JSON));

		assertThat(choose()).isEqualTo("Head Chef");
		this.server.verify();
	}

	@Test
	void noAnswerIsAnErrorNeverAGuess() {
		this.server.expect(requestTo("http://ai/internal/v1/escalation")).andRespond(withServerError());
		this.server.expect(requestTo("http://ai/internal/v1/escalation"))
			.andRespond(withSuccess("{\"designation\":null}", MediaType.APPLICATION_JSON));

		assertThatThrownBy(this::choose).isInstanceOf(RuntimeException.class);
		assertThatThrownBy(this::choose).isInstanceOf(RuntimeException.class);
	}

}
