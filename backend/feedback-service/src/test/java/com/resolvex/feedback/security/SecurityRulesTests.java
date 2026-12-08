package com.resolvex.feedback.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.resolvex.feedback.identity.Caller;
import com.resolvex.feedback.identity.IdentityUnavailableException;
import com.resolvex.feedback.identity.TenantServiceClient;

/**
 * Who may call feedback-service, with the real security setup. Only the token check and the call to tenant-service
 * are replaced. There are no form endpoints yet, so a caller who gets past security sees the shared 404.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SecurityRulesTests {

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
			.subject("admin-sub")
			.issuedAt(Instant.now())
			.expiresAt(Instant.now().plusSeconds(600))
			.build());
	}

	private void callerIs(Caller caller) {
		when(this.tenantService.whoIs(any(), any())).thenReturn(caller);
	}

	private ResultActions send(MockHttpServletRequestBuilder request) throws Exception {
		return this.mockMvc.perform(request.header("Authorization", "Bearer token"));
	}

	@Test
	void healthIsPublic() throws Exception {
		this.mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
	}

	@Test
	void withoutATokenTheAnswerIs401InTheSharedErrorShape() throws Exception {
		this.mockMvc.perform(get("/api/v1/forms"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.status").value(401))
			.andExpect(jsonPath("$.message").value("Not signed in"));
	}

	@Test
	void aTenantAdminGetsPastSecurity() throws Exception {
		callerIs(new Caller("admin-sub", "admin@spicegarden.lk", "Admin", TENANT, "TENANT_ADMIN", true));
		send(get("/api/v1/forms")).andExpect(status().isNotFound()).andExpect(jsonPath("$.status").value(404));
	}

	@Test
	void aBranchManagerIsRefused() throws Exception {
		callerIs(new Caller("admin-sub", "m@spicegarden.lk", "Manager", TENANT, "BRANCH_MANAGER", true));
		send(get("/api/v1/forms")).andExpect(status().isForbidden()).andExpect(jsonPath("$.status").value(403));
	}

	@Test
	void aStaffMemberIsRefused() throws Exception {
		callerIs(new Caller("admin-sub", "s@spicegarden.lk", "Staff", TENANT, "STAFF", true));
		send(get("/api/v1/forms")).andExpect(status().isForbidden());
	}

	@Test
	void someoneWithoutACompanyIsRefused() throws Exception {
		callerIs(new Caller("admin-sub", "g@gmail.com", "Google User", null, null, false));
		send(get("/api/v1/forms")).andExpect(status().isForbidden());
	}

	@Test
	void anAdminOfATenantThatIsNotVerifiedYetIsRefused() throws Exception {
		callerIs(new Caller("admin-sub", "a@new.lk", "New Admin", TENANT, "TENANT_ADMIN", false));
		send(get("/api/v1/forms")).andExpect(status().isForbidden());
	}

	@Test
	void whenTenantServiceIsDownTheAnswerIs503NotAnInvalidSession() throws Exception {
		when(this.tenantService.whoIs(any(), any()))
			.thenThrow(new IdentityUnavailableException("down", new RuntimeException("down")));
		send(get("/api/v1/forms")).andExpect(status().isServiceUnavailable())
			.andExpect(jsonPath("$.status").value(503));
	}

	@Test
	void pathsOutsideTheApiAreClosed() throws Exception {
		callerIs(new Caller("admin-sub", "admin@spicegarden.lk", "Admin", TENANT, "TENANT_ADMIN", true));
		send(get("/anything-else")).andExpect(status().isForbidden());
	}

}
