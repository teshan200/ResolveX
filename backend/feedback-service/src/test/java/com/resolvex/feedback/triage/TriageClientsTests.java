package com.resolvex.feedback.triage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class TriageClientsTests {

	private static final List<RoutingHierarchy.Level> LEVELS = List
		.of(new RoutingHierarchy.Level(1, List.of("Cashier")));

	private final RestClient.Builder builder = RestClient.builder();

	private final MockRestServiceServer server = MockRestServiceServer.bindTo(this.builder).build();

	private final RestClient client = this.builder.baseUrl("http://other").build();

	@Test
	void readsABranchsHierarchyWithTheInternalKey() {
		UUID tenant = UUID.randomUUID();
		UUID branch = UUID.randomUUID();
		this.server
			.expect(requestTo("http://other/internal/v1/tenants/" + tenant + "/branches/" + branch
					+ "/routing-hierarchy"))
			.andExpect(header("X-Internal-Key", "the-key"))
			.andRespond(withSuccess("""
					{"levels":[{"level":1,"designations":["Cashier"]}],"branchManagerFilled":false}""",
					MediaType.APPLICATION_JSON));

		RoutingHierarchy hierarchy = new RoutingClient(this.client, "the-key").forBranch(tenant, branch);

		assertEquals(LEVELS, hierarchy.levels());
		assertFalse(hierarchy.branchManagerFilled());
		this.server.verify();
	}

	@Test
	void sendsTheWordsAndReadsTheDecision() {
		this.server.expect(requestTo("http://other/internal/v1/triage"))
			.andExpect(header("X-Internal-Key", "the-key"))
			.andExpect(jsonPath("$.text").value("Wrong bill"))
			.andExpect(jsonPath("$.levels[0].designations[0]").value("Cashier"))
			.andRespond(withSuccess("""
					{"sentiment":"COMPLAINT","assignedDesignation":"Cashier","assignedLevel":1,
					 "accusedDesignation":null,"againstBranchManager":false,"priority":"HIGH","confidence":0.9,
					 "needsReview":false}""", MediaType.APPLICATION_JSON));

		TriageResult result = new AiTriageClient(this.client, "the-key").classify("Wrong bill", LEVELS);

		assertEquals(Sentiment.COMPLAINT, result.sentiment());
		assertEquals(Priority.HIGH, result.priority());
		assertEquals("Cashier", result.assignedDesignation());
		this.server.verify();
	}

	@Test
	void sendsAComplaintToTicketService() {
		UUID tenant = UUID.randomUUID();
		this.server.expect(requestTo("http://other/internal/v1/tenants/" + tenant + "/tickets"))
			.andExpect(header("X-Internal-Key", "the-key"))
			.andExpect(jsonPath("$.trackingCode").value("RX-7K4M9Q2X"))
			.andExpect(jsonPath("$.priority").value("HIGH"))
			.andExpect(jsonPath("$.againstBranchManager").value(false))
			.andExpect(jsonPath("$.submittedAt").value("2027-01-01T09:59:00Z"))
			.andRespond(withSuccess("{\"trackingCode\":\"RX-7K4M9Q2X\"}", MediaType.APPLICATION_JSON));

		new TicketServiceClient(this.client, "the-key").create(tenant,
				new NewTicket("RX-7K4M9Q2X", UUID.randomUUID(), "Colombo", "Table 7", "Wrong bill", Priority.HIGH,
						"Cashier", 1, null, false, false, 0.9, Instant.parse("2027-01-01T09:59:00Z")));

		this.server.verify();
	}

	@Test
	void anErrorOrAHalfAnswerMeansUnavailable() {
		this.server.expect(requestTo("http://other/internal/v1/triage")).andRespond(withServerError());
		this.server.expect(requestTo("http://other/internal/v1/triage"))
			.andRespond(withSuccess("{\"sentiment\":\"COMPLAINT\"}", MediaType.APPLICATION_JSON));
		AiTriageClient ai = new AiTriageClient(this.client, "the-key");

		assertThrows(TriageUnavailableException.class, () -> ai.classify("x", LEVELS));
		assertThrows(TriageUnavailableException.class, () -> ai.classify("x", LEVELS));
	}

}
