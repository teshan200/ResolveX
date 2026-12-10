package com.resolvex.org.mybranch;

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
import com.resolvex.org.employee.Employee;
import com.resolvex.org.employee.EmployeeRepository;
import com.resolvex.org.employee.EmployeeStatus;
import com.resolvex.org.identity.Caller;
import com.resolvex.org.identity.TenantServiceClient;

/**
 * Which branch a signed-in branch manager runs, through the real security setup and the real database. Only the
 * token check and the call to tenant-service are replaced. Each test rolls back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MyBranchApiTests {

	private static final UUID TENANT = UUID.randomUUID();

	private static final UUID OTHER_TENANT = UUID.randomUUID();

	private static final String MANAGER_EMAIL = "manager@spicegarden.lk";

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
			.subject("manager-sub")
			.issuedAt(Instant.now())
			.expiresAt(Instant.now().plusSeconds(600))
			.build());
	}

	private void callerIs(String role, UUID tenant, String email) {
		when(this.tenantService.whoIs(any(), any())).thenReturn(new Caller("manager-sub", email, "Manager", tenant, role, true));
	}

	private ResultActions ask() throws Exception {
		return this.mockMvc.perform(get("/api/v1/my-branch").header("Authorization", "Bearer token"));
	}

	private Branch branch(UUID tenant, String name) {
		return this.branches.saveAndFlush(
				new Branch(UUID.randomUUID(), tenant, name, "1 Main Street", "0112345678", "b@spicegarden.lk",
						BranchStatus.ACTIVE, Instant.now()));
	}

	private Employee manager(UUID tenant, UUID branchId, String email) {
		return this.employees.saveAndFlush(new Employee(UUID.randomUUID(), tenant, branchId, "Ayesha", email, null,
				true, EmployeeStatus.ACTIVE, Instant.now()));
	}

	@Test
	void aBranchManagerGetsTheirOwnBranch() throws Exception {
		Branch colombo = branch(TENANT, "Colombo");
		manager(TENANT, colombo.getId(), MANAGER_EMAIL);
		callerIs("BRANCH_MANAGER", TENANT, MANAGER_EMAIL);

		ask().andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(colombo.getId().toString()))
			.andExpect(jsonPath("$.name").value("Colombo"))
			.andExpect(jsonPath("$.status").value("Active"));
	}

	@Test
	void theEmailIsMatchedWithoutCaringAboutCase() throws Exception {
		Branch colombo = branch(TENANT, "Colombo");
		manager(TENANT, colombo.getId(), MANAGER_EMAIL);
		callerIs("BRANCH_MANAGER", TENANT, "Manager@SpiceGarden.lk");

		ask().andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Colombo"));
	}

	@Test
	void aManagerInAnotherCompanyWithTheSameEmailIsNotFoundHere() throws Exception {
		Branch theirs = branch(OTHER_TENANT, "Kandy");
		manager(OTHER_TENANT, theirs.getId(), MANAGER_EMAIL);
		callerIs("BRANCH_MANAGER", TENANT, MANAGER_EMAIL);

		ask().andExpect(status().isNotFound());
	}

	@Test
	void aBranchManagerWithoutAnEmployeeRecordGetsNotFound() throws Exception {
		callerIs("BRANCH_MANAGER", TENANT, "nobody@spicegarden.lk");

		ask().andExpect(status().isNotFound());
	}

	@Test
	void aRemovedManagerIsNotFound() throws Exception {
		Branch colombo = branch(TENANT, "Colombo");
		Employee removed = manager(TENANT, colombo.getId(), MANAGER_EMAIL);
		removed.remove(Instant.now());
		this.employees.saveAndFlush(removed);
		callerIs("BRANCH_MANAGER", TENANT, MANAGER_EMAIL);

		ask().andExpect(status().isNotFound());
	}

	@Test
	void aTenantAdminAndStaffAreRefused() throws Exception {
		callerIs("TENANT_ADMIN", TENANT, "admin@spicegarden.lk");
		ask().andExpect(status().isForbidden());

		callerIs("STAFF", TENANT, "staff@spicegarden.lk");
		ask().andExpect(status().isForbidden());
	}

	@Test
	void aBranchManagerCannotUseTheTenantAdminApi() throws Exception {
		callerIs("BRANCH_MANAGER", TENANT, MANAGER_EMAIL);

		this.mockMvc.perform(get("/api/v1/branches").header("Authorization", "Bearer token"))
			.andExpect(status().isForbidden());
	}

	@Test
	void noTokenIsRefused() throws Exception {
		this.mockMvc.perform(get("/api/v1/my-branch")).andExpect(status().isUnauthorized());
	}

}
