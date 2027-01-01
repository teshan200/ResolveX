package com.resolvex.ticket.sla;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class SlaClientsTests {

	private static final UUID TENANT = UUID.randomUUID();

	private final RestClient.Builder builder = RestClient.builder();

	private final MockRestServiceServer server = MockRestServiceServer.bindTo(this.builder).build();

	@Test
	void findsThePolicyOfAPriorityHoweverItIsWritten() {
		SlaServiceClient client = new SlaServiceClient(this.builder, "http://sla", "the-key");
		for (int i = 0; i < 2; i++) {
			this.server.expect(requestTo("http://sla/internal/v1/tenants/" + TENANT + "/sla-policies"))
				.andExpect(header("X-Internal-Key", "the-key"))
				.andRespond(withSuccess("""
						{"policies":[
						  {"priority":"Critical","acknowledgeMinutes":5,"resolveMinutes":30,"warnAtPercent":60},
						  {"priority":"High","acknowledgeMinutes":15,"resolveMinutes":45,"warnAtPercent":80}]}
						""", MediaType.APPLICATION_JSON));
		}

		assertThat(client.policy(TENANT, "HIGH")).isEqualTo(new SlaPolicy("High", 15, 45, 80));
		assertThatThrownBy(() -> client.policy(TENANT, "MEDIUM")).isInstanceOf(IllegalStateException.class);
	}

	@Test
	void tellsTheWorkflowWithReadableTimes() {
		SlaWorkflowClient client = new SlaWorkflowClient(this.builder, "http://workflow", "the-key");
		UUID assignment = UUID.randomUUID();
		String url = "http://workflow/internal/v1/tenants/" + TENANT + "/tickets/RX-7K4M9Q2X/sla-events";
		this.server.expect(requestTo(url))
			.andExpect(header("X-Internal-Key", "the-key"))
			.andExpect(content().json("""
					{"kind":"ASSIGNED","assignmentId":"%s","claimDueAt":"2027-01-01T10:15:00Z",
					 "resolveDueAt":"2027-01-01T10:45:00Z"}
					""".formatted(assignment)))
			.andRespond(withSuccess());
		this.server.expect(requestTo(url)).andRespond(withServerError());
		SlaWorkflowClient.Message message = new SlaWorkflowClient.Message("ASSIGNED", assignment,
				Instant.parse("2027-01-01T10:15:00Z"), Instant.parse("2027-01-01T10:45:00Z"));

		client.send(TENANT, "RX-7K4M9Q2X", message);
		assertThatThrownBy(() -> client.send(TENANT, "RX-7K4M9Q2X", message)).isInstanceOf(RuntimeException.class);
		this.server.verify();
	}

}
