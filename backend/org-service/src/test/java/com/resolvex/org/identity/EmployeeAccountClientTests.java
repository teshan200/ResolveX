package com.resolvex.org.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.resolvex.org.common.ApiException;
import com.resolvex.org.security.OrgAuthenticationToken;

class EmployeeAccountClientTests {

	private static final String BASE_URL = "http://tenant-service.test";

	private final UUID employeeId = UUID.randomUUID();

	private final RestClient.Builder builder = RestClient.builder();

	private final MockRestServiceServer server = MockRestServiceServer.bindTo(this.builder).build();

	private final EmployeeAccountClient client = new EmployeeAccountClient(this.builder,
			new TenantServiceProperties(BASE_URL, Duration.ofSeconds(60)));

	@BeforeEach
	void aSignedInAdministrator() {
		Jwt jwt = Jwt.withTokenValue("admin-token").header("alg", "RS256").subject("admin-sub")
			.issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
		SecurityContextHolder.getContext().setAuthentication(
				new OrgAuthenticationToken(jwt, new Caller("admin-sub", "a@x.lk", "Admin", UUID.randomUUID(), "TENANT_ADMIN", true),
						List.of()));
	}

	@AfterEach
	void clear() {
		SecurityContextHolder.clearContext();
	}

	@Test
	void savesWithTheAdministratorsOwnTokenAndNoTenantInTheBody() {
		this.server.expect(requestTo(BASE_URL + "/api/v1/employee-accounts/" + this.employeeId))
			.andExpect(method(HttpMethod.PUT))
			.andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
			.andExpect(jsonPath("$.email").value("kasun@x.lk"))
			.andExpect(jsonPath("$.role").value("STAFF"))
			.andExpect(jsonPath("$.tenantId").doesNotExist())
			.andRespond(withSuccess("{\"invited\":true}", MediaType.APPLICATION_JSON));

		this.client.save(this.employeeId, "Kasun Silva", "kasun@x.lk", "STAFF");

		this.server.verify();
	}

	@Test
	void removesTheAccount() {
		this.server.expect(requestTo(BASE_URL + "/api/v1/employee-accounts/" + this.employeeId))
			.andExpect(method(HttpMethod.DELETE))
			.andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
			.andRespond(withNoContent());

		this.client.remove(this.employeeId);

		this.server.verify();
	}

	@Test
	void aTakenEmailIsPassedOnAsAConflictOnTheEmailField() {
		this.server.expect(requestTo(BASE_URL + "/api/v1/employee-accounts/" + this.employeeId))
			.andRespond(withStatus(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_JSON)
				.body("{\"status\":409,\"message\":\"A ResolveX account with this email already exists.\","
						+ "\"errors\":{\"email\":\"A ResolveX account with this email already exists.\"}}"));

		assertThatThrownBy(() -> this.client.save(this.employeeId, "Kasun", "kasun@x.lk", "STAFF"))
			.isInstanceOfSatisfying(ApiException.class, (ex) -> {
				assertThat(ex.status()).isEqualTo(409);
				assertThat(ex.errors()).containsKey("email");
			});
	}

	@Test
	void anyOtherFailureIsReportedAsUnavailable() {
		this.server.expect(requestTo(BASE_URL + "/api/v1/employee-accounts/" + this.employeeId))
			.andRespond(withServerError());

		assertThatThrownBy(() -> this.client.save(this.employeeId, "Kasun", "kasun@x.lk", "STAFF"))
			.isInstanceOfSatisfying(ApiException.class, (ex) -> assertThat(ex.status()).isEqualTo(503));
	}

}
