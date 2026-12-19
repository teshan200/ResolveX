package com.resolvex.tenant.me;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.resolvex.tenant.tenant.Tenant;
import com.resolvex.tenant.tenant.TenantRepository;
import com.resolvex.tenant.tenant.TenantStatus;
import com.resolvex.tenant.user.TenantUser;
import com.resolvex.tenant.user.TenantUserRepository;
import com.resolvex.tenant.user.UserRole;
import com.resolvex.tenant.user.UserStatus;

/**
 * The whole request path with the real security setup and the real database. Only the token
 * verification is replaced, because there are no real Asgardeo tokens in a unit test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MeControllerTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TenantRepository tenants;

	@Autowired
	private TenantUserRepository users;

	@MockitoBean
	private JwtDecoder jwtDecoder;

	@Test
	void withoutATokenTheAnswerIs401InTheSharedErrorShape() throws Exception {
		this.mockMvc.perform(get("/api/v1/me"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.status").value(401))
			.andExpect(jsonPath("$.message").value("Not signed in"));
	}

	@Test
	void aTokenThatFailsVerificationIs401() throws Exception {
		when(this.jwtDecoder.decode("forged")).thenThrow(new BadJwtException("bad signature"));

		this.mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer forged"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.message").value("Not signed in"));
	}

	@Test
	void someoneWithoutATenantYetIsNotRegistered() throws Exception {
		givenToken("new-user", "new@example.com");

		this.mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer tok"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.subject").value("new-user"))
			.andExpect(jsonPath("$.registered").value(false))
			.andExpect(jsonPath("$.enabled").value(false))
			.andExpect(jsonPath("$.tenant").doesNotExist());
	}

	@Test
	void aRegisteredUserSeesTheirTenantAndRole() throws Exception {
		Tenant tenant = this.tenants.saveAndFlush(
				new Tenant(UUID.randomUUID(), "Spice Garden", TenantStatus.ACTIVE, Instant.now()));
		this.users.saveAndFlush(new TenantUser(UUID.randomUUID(), "owner-sub", tenant.getId(), "owner@example.com",
				"Marcus Vance", UserRole.TENANT_ADMIN, UserStatus.ACTIVE, Instant.now()));
		givenToken("owner-sub", "owner@example.com");

		this.mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer tok"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.registered").value(true))
			.andExpect(jsonPath("$.enabled").value(true))
			.andExpect(jsonPath("$.role").value("TENANT_ADMIN"))
			.andExpect(jsonPath("$.tenant.id").value(tenant.getId().toString()))
			.andExpect(jsonPath("$.tenant.name").value("Spice Garden"))
			.andExpect(jsonPath("$.tenant.status").value("ACTIVE"));
	}

	@Test
	void aSuspendedTenantIsVisibleButNotEnabled() throws Exception {
		Tenant tenant = this.tenants.saveAndFlush(
				new Tenant(UUID.randomUUID(), "Lotus Tea", TenantStatus.SUSPENDED, Instant.now()));
		this.users.saveAndFlush(new TenantUser(UUID.randomUUID(), "lotus-sub", tenant.getId(), "a@lotus.example",
				"Tharushi Peiris", UserRole.TENANT_ADMIN, UserStatus.ACTIVE, Instant.now()));
		givenToken("lotus-sub", "a@lotus.example");

		this.mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer tok"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.enabled").value(false))
			.andExpect(jsonPath("$.tenant.status").value("SUSPENDED"));
	}

	@Test
	void ourOwnFrontEndMayCallFromItsOrigin() throws Exception {
		this.mockMvc
			.perform(options("/api/v1/me").header("Origin", "http://localhost:5173")
				.header("Access-Control-Request-Method", "GET")
				.header("Access-Control-Request-Headers", "authorization"))
			.andExpect(status().isOk())
			.andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
	}

	@Test
	void anotherOriginIsRefused() throws Exception {
		this.mockMvc
			.perform(options("/api/v1/me").header("Origin", "https://evil.example")
				.header("Access-Control-Request-Method", "GET"))
			.andExpect(status().isForbidden());
	}

	private void givenToken(String subject, String email) {
		Jwt jwt = Jwt.withTokenValue("tok").header("alg", "RS256").subject(subject).claim("email", email).build();
		when(this.jwtDecoder.decode("tok")).thenReturn(jwt);
	}

}
