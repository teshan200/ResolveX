package com.resolvex.org.routing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.resolvex.org.branch.Branch;
import com.resolvex.org.branch.BranchRepository;
import com.resolvex.org.branch.BranchStatus;
import com.resolvex.org.employee.Employee;
import com.resolvex.org.employee.EmployeeRepository;
import com.resolvex.org.employee.EmployeeStatus;
import com.resolvex.org.hierarchy.DesignationRepository;
import com.resolvex.org.hierarchy.HierarchyLevelRepository;
import com.resolvex.org.hierarchy.HierarchyService;

/** Real database. Seeding a hierarchy commits on its own, so what is created here is removed afterwards. */
@SpringBootTest(properties = "resolvex.internal.api-key=test-internal-key")
@AutoConfigureMockMvc
class RoutingApiTests {

	private final UUID tenant = UUID.randomUUID();

	private final UUID branch = UUID.randomUUID();

	private final UUID otherBranch = UUID.randomUUID();

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private BranchRepository branches;

	@Autowired
	private EmployeeRepository employees;

	@Autowired
	private HierarchyService hierarchy;

	@Autowired
	private HierarchyLevelRepository levels;

	@Autowired
	private DesignationRepository designations;

	@Autowired
	private PlatformTransactionManager transactions;

	@Autowired
	private JdbcTemplate jdbc;

	@BeforeEach
	void aBranch() {
		this.branches.save(new Branch(this.branch, this.tenant, "Kandy", "1 Temple Road", "0812000000",
				"kandy@spicegarden.lk", BranchStatus.ACTIVE, Instant.now()));
	}

	@AfterEach
	void removeWhatWasCreated() {
		new TransactionTemplate(this.transactions).executeWithoutResult((status) -> {
			this.jdbc.update("delete from break_requests where tenant_id = ?", this.tenant);
			this.employees.deleteAll(this.employees.findByTenantIdAndRemovedAtIsNull(this.tenant));
			this.branches.deleteAllById(List.of(this.branch, this.otherBranch));
			this.designations.deleteAll(this.designations.findByTenantId(this.tenant));
			this.levels.deleteAllForTenant(this.tenant);
		});
	}

	private ResultActions read(UUID company, UUID ofBranch) throws Exception {
		return this.mockMvc
			.perform(get("/internal/v1/tenants/{tenant}/branches/{branch}/routing-hierarchy", company, ofBranch)
				.header("X-Internal-Key", "test-internal-key"));
	}

	/** Adds someone to the branch. A null designation means they are its Branch Manager. */
	private UUID employ(String designation, EmployeeStatus state, UUID atBranch) {
		UUID role = (designation == null) ? null : this.hierarchy.directory(this.tenant).placed(designation).getId();
		UUID id = UUID.randomUUID();
		this.employees.save(new Employee(id, this.tenant, atBranch, "Test Person", id + "@spicegarden.lk", role,
				designation == null, state, Instant.now()));
		return id;
	}

	private void breakOf(UUID employee, String state) {
		this.jdbc.update("insert into break_requests (id, tenant_id, employee_id, status) values (?, ?, ?, ?)",
				UUID.randomUUID(), this.tenant, employee, state);
	}

	private ResultActions available(UUID company, UUID ofBranch, String designation) throws Exception {
		return this.mockMvc
			.perform(get("/internal/v1/tenants/{tenant}/branches/{branch}/available-employees", company, ofBranch)
				.param("designation", designation)
				.header("X-Internal-Key", "test-internal-key"));
	}

	@Test
	void listsOnlyRolesHeldByActiveStaffOfTheBranchLowestFirst() throws Exception {
		employ("Head Waiter", EmployeeStatus.ACTIVE, this.branch);
		employ("Waiter / Waitress", EmployeeStatus.ACTIVE, this.branch);
		employ("Waiter / Waitress", EmployeeStatus.ACTIVE, this.branch);
		employ("Cashier / POS Operator", EmployeeStatus.INACTIVE, this.branch);
		this.branches.save(new Branch(this.otherBranch, this.tenant, "Galle", "2 Fort Road", "0912000000",
				"galle@spicegarden.lk", BranchStatus.ACTIVE, Instant.now()));
		employ("Floor Supervisor", EmployeeStatus.ACTIVE, this.otherBranch);
		employ(null, EmployeeStatus.ACTIVE, this.branch);

		read(this.tenant, this.branch).andExpect(status().isOk())
			.andExpect(jsonPath("$.levels.length()").value(3))
			.andExpect(jsonPath("$.levels[0].level").value(1))
			.andExpect(jsonPath("$.levels[0].designations.length()").value(1))
			.andExpect(jsonPath("$.levels[0].designations[0]").value("Waiter / Waitress"))
			.andExpect(jsonPath("$.levels[1].designations[0]").value("Head Waiter"))
			.andExpect(jsonPath("$.levels[2].level").value(4))
			.andExpect(jsonPath("$.levels[2].designations[0]").value("Branch Manager"))
			.andExpect(jsonPath("$.branchManagerFilled").value(true));
	}

	@Test
	void keepsTheBranchManagerLevelWhenNobodyHoldsIt() throws Exception {
		read(this.tenant, this.branch).andExpect(status().isOk())
			.andExpect(jsonPath("$.levels.length()").value(1))
			.andExpect(jsonPath("$.levels[0].designations[0]").value("Branch Manager"))
			.andExpect(jsonPath("$.branchManagerFilled").value(false));
	}

	@Test
	void anUnknownBranchIsNotFound() throws Exception {
		read(this.tenant, UUID.randomUUID()).andExpect(status().isNotFound());
	}

	@Test
	void refusesACallerWithoutTheInternalKey() throws Exception {
		String url = "/internal/v1/tenants/" + this.tenant + "/branches/" + this.branch + "/routing-hierarchy";

		this.mockMvc.perform(get(url)).andExpect(status().isUnauthorized());
		this.mockMvc.perform(get(url).header("X-Internal-Key", "wrong")).andExpect(status().isUnauthorized());
		// A signed-in user's token is not a way in either.
		this.mockMvc.perform(get(url).header("Authorization", "Bearer token")).andExpect(status().isUnauthorized());
	}

	@Test
	void anotherCompanyCannotReadThisBranch() throws Exception {
		UUID stranger = UUID.randomUUID();

		read(stranger, this.branch).andExpect(status().isNotFound());
		// Asking must not have given the unknown company a hierarchy of its own.
		assertThat(this.designations.countByTenantId(stranger)).isZero();
	}

	@Test
	void offersOnlyActiveHoldersOfTheRoleInTheBranch() throws Exception {
		UUID waiter = employ("Waiter / Waitress", EmployeeStatus.ACTIVE, this.branch);
		employ("Waiter / Waitress", EmployeeStatus.INACTIVE, this.branch);
		employ("Head Waiter", EmployeeStatus.ACTIVE, this.branch);
		this.branches.save(new Branch(this.otherBranch, this.tenant, "Galle", "2 Fort Road", "0912000000",
				"galle@spicegarden.lk", BranchStatus.ACTIVE, Instant.now()));
		employ("Waiter / Waitress", EmployeeStatus.ACTIVE, this.otherBranch);

		available(this.tenant, this.branch, "waiter / waitress").andExpect(status().isOk())
			.andExpect(jsonPath("$.employees.length()").value(1))
			.andExpect(jsonPath("$.employees[0].id").value(waiter.toString()))
			.andExpect(jsonPath("$.employees[0].name").value("Test Person"))
			.andExpect(jsonPath("$.employees[0].email").doesNotExist());
	}

	@Test
	void leavesOutOnlyPeopleWhoseBreakIsApproved() throws Exception {
		UUID away = employ("Waiter / Waitress", EmployeeStatus.ACTIVE, this.branch);
		breakOf(away, "APPROVED");
		UUID waiting = employ("Waiter / Waitress", EmployeeStatus.ACTIVE, this.branch);
		breakOf(waiting, "PENDING");
		UUID back = employ("Waiter / Waitress", EmployeeStatus.ACTIVE, this.branch);
		breakOf(back, "ENDED");

		available(this.tenant, this.branch, "Waiter / Waitress").andExpect(status().isOk())
			.andExpect(jsonPath("$.employees[*].id",
					containsInAnyOrder(waiting.toString(), back.toString())));
	}

	@Test
	void findsTheBranchManager() throws Exception {
		employ("Head Waiter", EmployeeStatus.ACTIVE, this.branch);
		UUID manager = employ(null, EmployeeStatus.ACTIVE, this.branch);

		available(this.tenant, this.branch, "Branch Manager").andExpect(status().isOk())
			.andExpect(jsonPath("$.employees.length()").value(1))
			.andExpect(jsonPath("$.employees[0].id").value(manager.toString()));
	}

	@Test
	void aRoleNobodyHoldsHasNobodyAvailable() throws Exception {
		available(this.tenant, this.branch, "Head Waiter").andExpect(status().isOk())
			.andExpect(jsonPath("$.employees.length()").value(0));
		available(this.tenant, this.branch, "Astronaut").andExpect(status().isOk())
			.andExpect(jsonPath("$.employees.length()").value(0));
	}

	@Test
	void availableEmployeesAreKeptInsideTheCompanyAndBehindTheKey() throws Exception {
		available(UUID.randomUUID(), this.branch, "Head Waiter").andExpect(status().isNotFound());
		this.mockMvc
			.perform(get("/internal/v1/tenants/{tenant}/branches/{branch}/available-employees", this.tenant,
					this.branch)
				.param("designation", "Head Waiter"))
			.andExpect(status().isUnauthorized());
	}

}
