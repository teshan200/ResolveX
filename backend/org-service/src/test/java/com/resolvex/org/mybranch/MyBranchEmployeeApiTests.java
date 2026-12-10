package com.resolvex.org.mybranch;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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
import org.springframework.http.MediaType;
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
import com.resolvex.org.hierarchy.HierarchyService;
import com.resolvex.org.identity.EmployeeAccountClient;
import com.resolvex.org.identity.Caller;
import com.resolvex.org.identity.TenantServiceClient;

/**
 * What a branch manager sees of their employees, through the real security setup and the real database. Only the
 * token check and the call to tenant-service are replaced. Each test rolls back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MyBranchEmployeeApiTests {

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

	@MockitoBean
	private EmployeeAccountClient accounts;

	@Autowired
	private HierarchyService hierarchy;

	private final UUID tenant = UUID.randomUUID();

	/** A designation from the company's starting hierarchy. */
	private String designation;

	private Employee ownStaff;

	private Employee otherStaff;

	@BeforeEach
	void aManagerOfColomboAndSomeoneAtKandy() {
		when(this.jwtDecoder.decode(any())).thenReturn(Jwt.withTokenValue("token")
			.header("alg", "RS256")
			.subject("manager-sub")
			.issuedAt(Instant.now())
			.expiresAt(Instant.now().plusSeconds(600))
			.build());
		callerIs("BRANCH_MANAGER", MANAGER_EMAIL);
		Branch colombo = branch("Colombo");
		Branch kandy = branch("Kandy");
		employee(colombo, "Ayesha", MANAGER_EMAIL, true);
		this.ownStaff = employee(colombo, "Nimal", "nimal@spicegarden.lk", false);
		this.otherStaff = employee(kandy, "Ravi", "ravi@spicegarden.lk", false);
		this.designation = this.hierarchy.eligible(this.tenant).groups().get(0).designations().get(0);
	}

	@Test
	void theListHasOnlyTheirOwnBranchWithoutTheManager() throws Exception {
		ask("/employees").andExpect(status().isOk())
			.andExpect(jsonPath("$.total").value(1))
			.andExpect(jsonPath("$.counts.all").value(1))
			.andExpect(jsonPath("$.items[?(@.name == 'Ayesha')]").isEmpty())
			.andExpect(jsonPath("$.items[?(@.name == 'Ravi')]").isEmpty());
	}

	@Test
	void aBranchIdInTheRequestIsIgnored() throws Exception {
		ask("/employees?branchId=" + this.otherStaff.getBranchId()).andExpect(status().isOk())
			.andExpect(jsonPath("$.total").value(1))
			.andExpect(jsonPath("$.items[?(@.name == 'Ravi')]").isEmpty());
	}

	@Test
	void theyCanOpenTheirOwnEmployeesProfile() throws Exception {
		ask("/employees/" + this.ownStaff.getId() + "/profile").andExpect(status().isOk())
			.andExpect(jsonPath("$.employee.name").value("Nimal"));
	}

	@Test
	void anEmployeeOfAnotherBranchIsNotFound() throws Exception {
		ask("/employees/" + this.otherStaff.getId() + "/profile").andExpect(status().isNotFound());
	}

	@Test
	void theyGetTheDesignationsToChooseFrom() throws Exception {
		ask("/designations").andExpect(status().isOk()).andExpect(jsonPath("$.groups").isArray());
	}

	@Test
	void someoneWithoutABranchGetsNothing() throws Exception {
		callerIs("BRANCH_MANAGER", "nobody@spicegarden.lk");

		ask("/employees").andExpect(status().isNotFound());
		ask("/designations").andExpect(status().isNotFound());
	}

	@Test
	void onlyBranchManagersMayUseThese() throws Exception {
		callerIs("TENANT_ADMIN", "admin@spicegarden.lk");
		ask("/employees").andExpect(status().isForbidden());

		callerIs("STAFF", "nimal@spicegarden.lk");
		ask("/employees").andExpect(status().isForbidden());
	}

	@Test
	void theyCanAddStaffToTheirOwnBranch() throws Exception {
		add(newStaff("kamal@spicegarden.lk", this.designation, "")).andExpect(status().isCreated())
			.andExpect(jsonPath("$.branchName").value("Colombo"))
			.andExpect(jsonPath("$.designation").value(this.designation));

		verify(this.accounts).save(any(), eq("Kamal"), eq("kamal@spicegarden.lk"), eq("STAFF"));
	}

	@Test
	void aBranchOrManagerChoiceInTheRequestIsIgnored() throws Exception {
		add(newStaff("kamal@spicegarden.lk", this.designation,
				",\"branchId\":\"" + this.otherStaff.getBranchId() + "\",\"branchManager\":true"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.branchName").value("Colombo"))
			.andExpect(jsonPath("$.designation").value(this.designation));

		verify(this.accounts).save(any(), any(), any(), eq("STAFF"));
	}

	@Test
	void branchManagerIsNotADesignationTheyCanGive() throws Exception {
		add(newStaff("kamal@spicegarden.lk", "Branch Manager", "")).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.designation").exists());

		verify(this.accounts, never()).save(any(), any(), any(), any());
	}

	@Test
	void anEmailUsedAtAnotherBranchIsRefused() throws Exception {
		add(newStaff("ravi@spicegarden.lk", this.designation, "")).andExpect(status().isConflict())
			.andExpect(jsonPath("$.errors.email").exists());
	}

	@Test
	void aTenantAdminCannotAddThroughThisPath() throws Exception {
		callerIs("TENANT_ADMIN", "admin@spicegarden.lk");

		add("{}").andExpect(status().isForbidden());
	}

	private static String newStaff(String email, String designation, String extra) {
		return "{\"name\":\"Kamal\",\"email\":\"" + email + "\",\"designation\":\"" + designation + "\"" + extra + "}";
	}

	private ResultActions add(String json) throws Exception {
		return this.mockMvc.perform(post("/api/v1/my-branch/employees").header("Authorization", "Bearer token")
			.contentType(MediaType.APPLICATION_JSON)
			.content(json));
	}

	private void callerIs(String role, String email) {
		when(this.tenantService.whoIs(any(), any()))
			.thenReturn(new Caller("manager-sub", email, "Manager", this.tenant, role, true));
	}

	private ResultActions ask(String path) throws Exception {
		return this.mockMvc.perform(get("/api/v1/my-branch" + path).header("Authorization", "Bearer token"));
	}

	private Branch branch(String name) {
		return this.branches.saveAndFlush(new Branch(UUID.randomUUID(), this.tenant, name, "1 Main Street", "0112345678",
				"b@spicegarden.lk", BranchStatus.ACTIVE, Instant.now()));
	}

	private Employee employee(Branch branch, String name, String email, boolean manager) {
		return this.employees.saveAndFlush(new Employee(UUID.randomUUID(), this.tenant, branch.getId(), name, email, null,
				manager, EmployeeStatus.ACTIVE, Instant.now()));
	}

}
