package com.resolvex.ticket.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.resolvex.ticket.identity.Caller;
import com.resolvex.ticket.identity.IdentityUnavailableException;
import com.resolvex.ticket.identity.TenantServiceClient;

/**
 * Who may call ticket-service, with the real security setup. Only the token check and the call to tenant-service
 * are replaced. The paths used here have nothing behind them, so "let in" means 404.
 */
@SpringBootTest(properties = "resolvex.internal.api-key=test-internal-key")
@AutoConfigureMockMvc
class SecurityRulesTests {

	private static final String STAFF_PATH = "/api/v1/my-tickets/nothing/here";

	private static final String INTERNAL_PATH = "/internal/v1/nothing-here";

	private static final String KEY_HEADER = "X-Internal-Key";

	private static final UUID TENANT = UUID.randomUUID();

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private JwtDecoder jwtDecoder;

	@MockitoBean
	private TenantServiceClient tenantService;

	@BeforeEach
	void aVerifiedToken() {
		when(this.jwtDecoder.decode(any())).thenReturn(Jwt.withTokenValue("token")
			.header("alg", "RS256")
			.subject("staff-sub")
			.issuedAt(Instant.now())
			.expiresAt(Instant.now().plusSeconds(600))
			.build());
	}

	private void callerIs(UUID tenant, String role, boolean enabled) {
		when(this.tenantService.whoIs(any(), any()))
			.thenReturn(new Caller("staff-sub", "nimal@spicegarden.lk", "Nimal", tenant, role, enabled));
	}

	private ResultActions read(String path) throws Exception {
		return this.mockMvc.perform(get(path).header("Authorization", "Bearer token"));
	}

	@Test
	void healthIsPublic() throws Exception {
		this.mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
	}

	@Test
	void withoutATokenTheAnswerIs401InTheSharedErrorShape() throws Exception {
		this.mockMvc.perform(get(STAFF_PATH))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.status").value(401))
			.andExpect(jsonPath("$.message").value("Not signed in"));
	}

	@Test
	void staffReachTheirOwnTickets() throws Exception {
		callerIs(TENANT, "STAFF", true);
		read(STAFF_PATH).andExpect(status().isNotFound());
	}

	@ParameterizedTest
	@ValueSource(strings = { "SUPER_ADMIN", "TENANT_ADMIN", "BRANCH_MANAGER" })
	void otherRolesAreRefused(String role) throws Exception {
		callerIs(TENANT, role, true);
		read(STAFF_PATH).andExpect(status().isForbidden()).andExpect(jsonPath("$.status").value(403));
	}

	@Test
	void aDisabledStaffMemberOrSomeoneWithoutACompanyIsRefused() throws Exception {
		callerIs(TENANT, "STAFF", false);
		read(STAFF_PATH).andExpect(status().isForbidden());
		callerIs(null, null, false);
		read(STAFF_PATH).andExpect(status().isForbidden());
	}

	@Test
	void whenTenantServiceIsDownTheAnswerIs503NotAnInvalidSession() throws Exception {
		when(this.tenantService.whoIs(any(), any()))
			.thenThrow(new IdentityUnavailableException("down", new RuntimeException("down")));
		read(STAFF_PATH).andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.status").value(503));
	}

	@Test
	void everythingElseIsClosed() throws Exception {
		callerIs(TENANT, "STAFF", true);
		read("/api/v1/tickets").andExpect(status().isForbidden());
		read("/anything-else").andExpect(status().isForbidden());
	}

	@Test
	void theInternalKeyOpensInternalCallsAndNothingElse() throws Exception {
		this.mockMvc.perform(get(INTERNAL_PATH)).andExpect(status().isUnauthorized());
		this.mockMvc.perform(get(INTERNAL_PATH).header(KEY_HEADER, "wrong")).andExpect(status().isUnauthorized());
		callerIs(TENANT, "STAFF", true);
		read(INTERNAL_PATH).andExpect(status().isUnauthorized());

		this.mockMvc.perform(get(INTERNAL_PATH).header(KEY_HEADER, "test-internal-key"))
			.andExpect(status().isNotFound());
		this.mockMvc.perform(get(STAFF_PATH).header(KEY_HEADER, "test-internal-key"))
			.andExpect(status().isUnauthorized());
	}

}
