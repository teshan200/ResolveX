package com.resolvex.ticket.org;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.resolvex.ticket.common.ApiException;

class OrgServiceClientTests {

	private static final UUID TENANT = UUID.randomUUID();

	private static final UUID BRANCH = UUID.randomUUID();

	private static final String BASE = "http://org/internal/v1/tenants/" + TENANT + "/branches/" + BRANCH;

	private final RestClient.Builder builder = RestClient.builder();

	private final MockRestServiceServer server = MockRestServiceServer.bindTo(this.builder).build();

	private final OrgServiceClient client = new OrgServiceClient(this.builder, "http://org", "the-key");

	@Test
	void asksForTheHoldersOfADesignationWithTheKey() {
		UUID nimal = UUID.randomUUID();
		this.server.expect(requestTo(BASE + "/available-employees?designation=Waiter%20%2F%20Waitress%20%26%20Host"))
			.andExpect(header("X-Internal-Key", "the-key"))
			.andRespond(withSuccess("{\"employees\":[{\"id\":\"%s\",\"name\":\"Nimal\"}]}".formatted(nimal),
					MediaType.APPLICATION_JSON));

		assertThat(this.client.available(TENANT, BRANCH, "Waiter / Waitress & Host"))
			.containsExactly(new Person(nimal, "Nimal"));
		this.server.verify();
	}

	@Test
	void findsTheEmployeeWithTheirOwnToken() {
		UUID nimal = UUID.randomUUID();
		this.server.expect(requestTo("http://org/api/v1/my-profile"))
			.andExpect(header("Authorization", "Bearer their-token"))
			.andRespond(withSuccess("{\"id\":\"%s\",\"fullName\":\"Nimal\",\"level\":1}".formatted(nimal),
					MediaType.APPLICATION_JSON));

		assertThat(this.client.me("their-token")).isEqualTo(new Person(nimal, "Nimal"));
	}

	@Test
	void noEmployeeRecordIs404AndAnythingElseIs503() {
		this.server.expect(requestTo("http://org/api/v1/my-profile")).andRespond(withResourceNotFound());
		this.server.expect(requestTo("http://org/api/v1/my-profile")).andRespond(withServerError());
		this.server.expect(requestTo("http://org/api/v1/my-profile"))
			.andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

		for (int status : new int[] { 404, 503, 503 }) {
			assertThatThrownBy(() -> this.client.me("t")).isInstanceOfSatisfying(ApiException.class,
					(ex) -> assertThat(ex.status()).isEqualTo(status));
		}
	}

	@Test
	void readsTheHierarchy() {
		this.server.expect(requestTo(BASE + "/routing-hierarchy"))
			.andExpect(header("X-Internal-Key", "the-key"))
			.andRespond(withSuccess("""
					{"levels":[{"level":1,"designations":["Cashier"]}],"branchManagerFilled":true}
					""", MediaType.APPLICATION_JSON));

		assertThat(this.client.hierarchy(TENANT, BRANCH).levels().getFirst().designations()).containsExactly("Cashier");
	}

	@Test
	void anErrorOrAnUnreadableAnswerIsNeverTakenForNobody() {
		this.server.expect(requestTo(BASE + "/available-employees?designation=Cashier")).andRespond(withServerError());
		this.server.expect(requestTo(BASE + "/available-employees?designation=Cashier"))
			.andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

		assertThatThrownBy(() -> this.client.available(TENANT, BRANCH, "Cashier"))
			.isInstanceOf(RuntimeException.class);
		assertThatThrownBy(() -> this.client.available(TENANT, BRANCH, "Cashier"))
			.isInstanceOf(RuntimeException.class);
	}

}
