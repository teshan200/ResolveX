package com.resolvex.org.mybreak;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import com.resolvex.org.employee.Employee;
import com.resolvex.org.employee.EmployeeRepository;
import com.resolvex.org.employee.EmployeeStatus;
import com.resolvex.org.identity.Caller;
import com.resolvex.org.identity.TenantServiceClient;

/**
 * A staff member's own break, through the real security setup and the real database. Only the token check and
 * the call to tenant-service are replaced. Each test rolls back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MyBreakApiTests {

	private static final UUID TENANT = UUID.randomUUID();

	private static final String EMAIL = "waiter@spicegarden.lk";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private BranchRepository branches;

	@Autowired
	private EmployeeRepository employees;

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

	private void callerIs(String role, UUID tenant) {
		when(this.tenantService.whoIs(any(), any()))
			.thenReturn(new Caller("staff-sub", EMAIL, "Waiter", tenant, role, true));
	}

	private void employeeExists(UUID tenant) {
		Branch branch = this.branches.saveAndFlush(new Branch(UUID.randomUUID(), tenant, "Colombo", "1 Main Street",
				"0112345678", "b@spicegarden.lk", BranchStatus.ACTIVE, Instant.now()));
		this.employees.saveAndFlush(new Employee(UUID.randomUUID(), tenant, branch.getId(), "Waiter", EMAIL, null,
				false, EmployeeStatus.ACTIVE, Instant.now()));
	}

	private ResultActions read() throws Exception {
		return this.mockMvc.perform(get("/api/v1/my-break").header("Authorization", "Bearer token"));
	}

	private ResultActions ask() throws Exception {
		return this.mockMvc.perform(post("/api/v1/my-break").header("Authorization", "Bearer token"));
	}

	@Test
	void staffWhoNeverAskedHaveNoBreak() throws Exception {
		employeeExists(TENANT);
		callerIs("STAFF", TENANT);

		read().andExpect(status().isOk()).andExpect(jsonPath("$.status").value("NONE"));
	}

	@Test
	void aRequestIsPendingAndCannotBeMadeTwice() throws Exception {
		employeeExists(TENANT);
		callerIs("STAFF", TENANT);

		ask().andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("PENDING"));
		read().andExpect(jsonPath("$.status").value("PENDING"));
		ask().andExpect(status().isConflict());
	}

	@Test
	void theSameEmailInAnotherCompanyIsNotFound() throws Exception {
		employeeExists(UUID.randomUUID());
		callerIs("STAFF", TENANT);

		read().andExpect(status().isNotFound());
		ask().andExpect(status().isNotFound());
	}

	@Test
	void managersAndAdministratorsCannotUseIt() throws Exception {
		callerIs("BRANCH_MANAGER", TENANT);
		ask().andExpect(status().isForbidden());
		callerIs("TENANT_ADMIN", TENANT);
		ask().andExpect(status().isForbidden());
	}

	@Test
	void staffStillCannotUseTheAdministratorApi() throws Exception {
		callerIs("STAFF", TENANT);

		this.mockMvc.perform(get("/api/v1/employees").header("Authorization", "Bearer token"))
			.andExpect(status().isForbidden());
	}

}
