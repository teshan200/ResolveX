package com.resolvex.org.platform;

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
import org.springframework.transaction.annotation.Transactional;

import com.resolvex.org.branch.Branch;
import com.resolvex.org.branch.BranchRepository;
import com.resolvex.org.branch.BranchStatus;
import com.resolvex.org.identity.Caller;
import com.resolvex.org.identity.TenantServiceClient;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BranchCountApiTests {

	private static final String URL = "/api/v1/platform/branch-counts";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private BranchRepository branches;

	@MockitoBean
	private JwtDecoder jwtDecoder;

	@MockitoBean
	private TenantServiceClient tenantService;

	private final UUID company = UUID.randomUUID();

	@BeforeEach
	void aVerifiedToken() {
		when(this.jwtDecoder.decode(any())).thenReturn(Jwt.withTokenValue("token")
			.header("alg", "RS256")
			.subject("sub")
			.issuedAt(Instant.now())
			.expiresAt(Instant.now().plusSeconds(600))
			.build());
	}

	@Test
	void aSuperAdminGetsACountForEveryCompanyAskedAbout() throws Exception {
		as("SUPER_ADMIN");
		this.branches.saveAndFlush(new Branch(UUID.randomUUID(), this.company, "Kandy", "Road", "+94 11 234 5678",
				"kandy@example.com", BranchStatus.values()[0], Instant.now()));
		UUID empty = UUID.randomUUID();

		counts(this.company + "," + empty).andExpect(status().isOk())
			.andExpect(jsonPath("$." + this.company).value(1))
			.andExpect(jsonPath("$." + empty).value(0));
	}

	@Test
	void aCompanyAdministratorIsRefused() throws Exception {
		as("TENANT_ADMIN");

		counts(this.company.toString()).andExpect(status().isForbidden());
	}

	private void as(String role) {
		when(this.tenantService.whoIs(any(), any()))
			.thenReturn(new Caller("sub", "a@example.com", "A", UUID.randomUUID(), role, true));
	}

	private ResultActions counts(String ids) throws Exception {
		return this.mockMvc.perform(get(URL).param("companyIds", ids).header("Authorization", "Bearer token"));
	}

}
