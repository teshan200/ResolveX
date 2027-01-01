package com.resolvex.org.myprofile;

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
import com.resolvex.org.hierarchy.Designation;
import com.resolvex.org.hierarchy.DesignationRepository;
import com.resolvex.org.identity.Caller;
import com.resolvex.org.identity.TenantServiceClient;

/**
 * A staff member's own details, through the real security setup and the real database. Only the token check and
 * the call to tenant-service are replaced. Each test rolls back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MyProfileApiTests {

	private static final UUID TENANT = UUID.randomUUID();

	private static final String EMAIL = "waiter@spicegarden.lk";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private BranchRepository branches;

	@Autowired
	private EmployeeRepository employees;

	@Autowired
	private DesignationRepository designations;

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

	private ResultActions read() throws Exception {
		return this.mockMvc.perform(get("/api/v1/my-profile").header("Authorization", "Bearer token"));
	}

	@Test
	void staffGetTheirOwnDesignationLevelAndBranch() throws Exception {
		Branch branch = this.branches.saveAndFlush(new Branch(UUID.randomUUID(), TENANT, "Colombo", "1 Main Street",
				"0112345678", "b@spicegarden.lk", BranchStatus.ACTIVE, Instant.now()));
		Designation waiter = this.designations
			.saveAndFlush(new Designation(UUID.randomUUID(), TENANT, "Waiter", null, 0, Instant.now()));
		UUID employeeId = UUID.randomUUID();
		this.employees.saveAndFlush(new Employee(employeeId, TENANT, branch.getId(), "Nimal Perera", EMAIL,
				waiter.getId(), false, EmployeeStatus.ACTIVE, Instant.now()));
		callerIs("STAFF", TENANT);

		read().andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(employeeId.toString()))
			.andExpect(jsonPath("$.fullName").value("Nimal Perera"))
			.andExpect(jsonPath("$.designation").value("Waiter"))
			.andExpect(jsonPath("$.level").isEmpty())
			.andExpect(jsonPath("$.branchName").value("Colombo"));
	}

	@Test
	void someoneWithoutAnEmployeeRecordGetsNotFound() throws Exception {
		callerIs("STAFF", TENANT);

		read().andExpect(status().isNotFound());
	}

	@Test
	void managersAndAdministratorsCannotUseIt() throws Exception {
		callerIs("BRANCH_MANAGER", TENANT);
		read().andExpect(status().isForbidden());
		callerIs("TENANT_ADMIN", TENANT);
		read().andExpect(status().isForbidden());
	}

}
