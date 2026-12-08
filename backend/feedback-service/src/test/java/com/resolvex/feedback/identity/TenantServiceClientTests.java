package com.resolvex.feedback.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class TenantServiceClientTests {

	private static final UUID TENANT = UUID.randomUUID();

	private static final String ADMIN = """
			{"subject":"sub-1","email":"a@x.lk","name":"A","registered":true,"enabled":true,"role":"TENANT_ADMIN",
			 "tenant":{"id":"%s","name":"Spice Garden","status":"ACTIVE"}}
			""".formatted(TENANT);

	private static final String GOOGLE_USER = """
			{"subject":"sub-2","email":"g@gmail.com","name":"G","registered":false,"enabled":false,"role":null,"tenant":null}
			""";

	private final RestClient.Builder builder = RestClient.builder();

	private final MockRestServiceServer server = MockRestServiceServer.bindTo(this.builder).build();

	private final TenantServiceProperties properties = new TenantServiceProperties("http://tenant-service",
			Duration.ofSeconds(60));

	private TenantServiceClient clientAt(Instant now) {
		return new TenantServiceClient(this.builder, this.properties, Clock.fixed(now, ZoneOffset.UTC));
	}

	@Test
	void readsTheCallerFromTenantServiceAndPassesTheTokenOn() {
		this.server.expect(requestTo("http://tenant-service/api/v1/me"))
			.andExpect(header("Authorization", "Bearer the-token"))
			.andRespond(withSuccess(ADMIN, MediaType.APPLICATION_JSON));

		Caller caller = clientAt(Instant.now()).whoIs("sub-1", "the-token");

		assertEquals(TENANT, caller.tenantId());
		assertTrue(caller.isTenantAdmin());
		this.server.verify();
	}

	@Test
	void someoneWithoutACompanyIsNotATenantAdmin() {
		this.server.expect(requestTo("http://tenant-service/api/v1/me"))
			.andRespond(withSuccess(GOOGLE_USER, MediaType.APPLICATION_JSON));

		Caller caller = clientAt(Instant.now()).whoIs("sub-2", "t");

		assertFalse(caller.isTenantAdmin());
	}

	@Test
	void anAnswerIsReusedForTheCacheTimeAndAskedAgainAfterwards() {
		Instant start = Instant.parse("2026-12-01T10:00:00Z");
		this.server.expect(ExpectedCount.once(), requestTo("http://tenant-service/api/v1/me"))
			.andRespond(withSuccess(ADMIN, MediaType.APPLICATION_JSON));
		TenantServiceClient first = clientAt(start);
		first.whoIs("sub-1", "t");
		first.whoIs("sub-1", "t");
		this.server.verify();

		// A later moment, past the 60 seconds, asks tenant-service again.
		this.server.reset();
		this.server.expect(ExpectedCount.once(), requestTo("http://tenant-service/api/v1/me"))
			.andRespond(withSuccess(ADMIN, MediaType.APPLICATION_JSON));
		TenantServiceClient later = clientAt(start.plusSeconds(120));
		later.whoIs("sub-9", "t");
		this.server.verify();
	}

	@Test
	void anErrorFromTenantServiceMeansUnavailableNeverAGuess() {
		this.server.expect(requestTo("http://tenant-service/api/v1/me")).andRespond(withServerError());

		assertThrows(IdentityUnavailableException.class, () -> clientAt(Instant.now()).whoIs("sub-1", "t"));
	}

}
