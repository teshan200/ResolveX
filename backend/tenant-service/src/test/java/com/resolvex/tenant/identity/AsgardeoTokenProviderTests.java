package com.resolvex.tenant.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class AsgardeoTokenProviderTests {

	private static final String BASE_URL = "https://asgardeo.test/t/org";

	private final AsgardeoApiProperties properties = new AsgardeoApiProperties(BASE_URL, "client-id", "client-secret",
			List.of("internal_user_mgt_create", "internal_user_mgt_delete"), "DEFAULT");

	private final RestClient.Builder builder = RestClient.builder();

	private final MockRestServiceServer server = MockRestServiceServer.bindTo(this.builder).build();

	private final MutableClock clock = new MutableClock(Instant.parse("2026-11-08T12:00:00Z"));

	private final AsgardeoTokenProvider provider = new AsgardeoTokenProvider(this.properties, this.builder, this.clock);

	@Test
	void asksForATokenWithBasicAuthAndTheConfiguredScopes() {
		String basic = Base64.getEncoder().encodeToString("client-id:client-secret".getBytes(StandardCharsets.UTF_8));
		this.server.expect(requestTo(BASE_URL + "/oauth2/token"))
			.andExpect(method(HttpMethod.POST))
			.andExpect(header(HttpHeaders.AUTHORIZATION, "Basic " + basic))
			.andExpect(content().formDataContains(
					Map.of("grant_type", "client_credentials", "scope", "internal_user_mgt_create internal_user_mgt_delete")))
			.andRespond(withSuccess(tokenResponse("token-1", 3600), MediaType.APPLICATION_JSON));

		assertThat(this.provider.accessToken()).isEqualTo("token-1");
		this.server.verify();
	}

	@Test
	void reusesTheTokenWhileItIsValid() {
		this.server.expect(requestTo(BASE_URL + "/oauth2/token"))
			.andRespond(withSuccess(tokenResponse("token-1", 3600), MediaType.APPLICATION_JSON));

		assertThat(this.provider.accessToken()).isEqualTo("token-1");
		this.clock.advanceSeconds(1800);
		assertThat(this.provider.accessToken()).isEqualTo("token-1");
		this.server.verify();
	}

	@Test
	void asksAgainShortlyBeforeTheTokenExpires() {
		this.server.expect(requestTo(BASE_URL + "/oauth2/token"))
			.andRespond(withSuccess(tokenResponse("token-1", 3600), MediaType.APPLICATION_JSON));
		this.server.expect(requestTo(BASE_URL + "/oauth2/token"))
			.andRespond(withSuccess(tokenResponse("token-2", 3600), MediaType.APPLICATION_JSON));

		assertThat(this.provider.accessToken()).isEqualTo("token-1");
		this.clock.advanceSeconds(3600 - 30);
		assertThat(this.provider.accessToken()).isEqualTo("token-2");
		this.server.verify();
	}

	@Test
	void failsClearlyWhenTheCredentialsAreMissing() {
		AsgardeoApiProperties missing = new AsgardeoApiProperties(BASE_URL, "", "", List.of(), "DEFAULT");
		AsgardeoTokenProvider unconfigured = new AsgardeoTokenProvider(missing, RestClient.builder(), this.clock);

		assertThatThrownBy(unconfigured::accessToken).isInstanceOf(IdentityProviderUnavailableException.class)
			.hasMessageContaining("not configured");
	}

	@Test
	void reportsAnUnavailableProviderWhenAsgardeoRefusesTheCredentials() {
		this.server.expect(requestTo(BASE_URL + "/oauth2/token")).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

		assertThatThrownBy(this.provider::accessToken).isInstanceOf(IdentityProviderUnavailableException.class);
	}

	private static String tokenResponse(String token, int expiresIn) {
		return "{\"access_token\":\"" + token + "\",\"token_type\":\"Bearer\",\"expires_in\":" + expiresIn + "}";
	}

	/** A clock the test can move forward. */
	static class MutableClock extends Clock {

		private Instant now;

		MutableClock(Instant start) {
			this.now = start;
		}

		void advanceSeconds(long seconds) {
			this.now = this.now.plusSeconds(seconds);
		}

		@Override
		public Instant instant() {
			return this.now;
		}

		@Override
		public java.time.ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(java.time.ZoneId zone) {
			return this;
		}

	}

}
