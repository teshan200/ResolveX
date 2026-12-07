package com.resolvex.org.employee;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.resolvex.org.common.ApiException;
import com.resolvex.org.identity.Caller;
import com.resolvex.org.identity.EmployeeAccountClient;
import com.resolvex.org.identity.TenantServiceClient;

/**
 * The whole request path with the real security setup and the real database. A company's first hierarchy is created
 * in its own transaction, so this class does not roll back: it removes what it created instead.
 */
@SpringBootTest
@AutoConfigureMockMvc
class EmployeeApiTests {

	private final UUID tenant = UUID.randomUUID();

	private final UUID otherTenant = UUID.randomUUID();

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbc;

	@MockitoBean
	private JwtDecoder jwtDecoder;

	@MockitoBean
	private TenantServiceClient tenantService;

	@MockitoBean
	private EmployeeAccountClient accounts;

	private String colombo;

	private String kandy;

	@BeforeEach
	void aTenantAdminWithTwoBranches() throws Exception {
		when(this.jwtDecoder.decode(any())).thenReturn(Jwt.withTokenValue("token")
			.header("alg", "RS256")
			.subject("admin-sub")
			.issuedAt(Instant.now())
			.expiresAt(Instant.now().plusSeconds(600))
			.build());
		asTenantAdmin(this.tenant);
		this.colombo = addBranch("Colombo Branch");
		this.kandy = addBranch("Kandy Branch");
	}

	@AfterEach
	void removeWhatWasCreated() {
		for (UUID id : new UUID[] { this.tenant, this.otherTenant }) {
			this.jdbc.update("update branches set manager_employee_id = null where tenant_id = ?", id);
			this.jdbc.update("delete from employees where tenant_id = ?", id);
			this.jdbc.update("delete from branches where tenant_id = ?", id);
			this.jdbc.update("delete from designations where tenant_id = ?", id);
			this.jdbc.update("delete from hierarchy_levels where tenant_id = ?", id);
		}
	}

	private void asTenantAdmin(UUID id) {
		when(this.tenantService.whoIs(any(), any()))
			.thenReturn(new Caller("admin-sub", "admin@spicegarden.lk", "Admin", id, "TENANT_ADMIN", true));
	}

	private ResultActions send(MockHttpServletRequestBuilder request) throws Exception {
		return this.mockMvc.perform(request.header("Authorization", "Bearer token"));
	}

	private ResultActions postJson(String path, String json) throws Exception {
		return send(post(path).contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private ResultActions patchJson(String path, String json) throws Exception {
		return send(patch(path).contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private static String id(ResultActions result) throws Exception {
		return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
	}

	private String addBranch(String name) throws Exception {
		return id(postJson("/api/v1/branches", "{\"name\":\"" + name
				+ "\",\"address\":\"A Road\",\"phone\":\"+94 11 234 5678\",\"email\":\"b@spicegarden.lk\"}")
			.andExpect(status().isCreated()));
	}

	private String json(String name, String email, String designation, String branchId) {
		return "{\"name\":\"" + name + "\",\"email\":\"" + email + "\",\"designation\":\"" + designation
				+ "\",\"branchId\":\"" + branchId + "\"}";
	}

	private String addEmployee(String name, String email, String designation, String branchId) throws Exception {
		return id(postJson("/api/v1/employees", json(name, email, designation, branchId)).andExpect(status().isCreated()));
	}

	private String addManager(String name, String email, String branchId) throws Exception {
		return id(postJson("/api/v1/employees", "{\"name\":\"" + name + "\",\"email\":\"" + email + "\",\"branchId\":\""
				+ branchId + "\",\"branchManager\":true}").andExpect(status().isCreated()));
	}

	// ---- who may call ----

	@Test
	void onlyATenantAdminMayUseEmployees() throws Exception {
		this.mockMvc.perform(get("/api/v1/employees")).andExpect(status().isUnauthorized());
		when(this.tenantService.whoIs(any(), any()))
			.thenReturn(new Caller("admin-sub", "m@spicegarden.lk", "Manager", this.tenant, "BRANCH_MANAGER", true));
		send(get("/api/v1/employees")).andExpect(status().isForbidden());
		send(get("/api/v1/branch-options")).andExpect(status().isForbidden());
	}

	// ---- sign-in accounts (tenant-service) ----

	@Test
	void addingAnEmployeeAsksForAStaffAccount() throws Exception {
		String id = addEmployee("Kasun Silva", "kasun@spicegarden.lk", "Waiter / Waitress", this.colombo);

		verify(this.accounts).save(UUID.fromString(id), "Kasun Silva", "kasun@spicegarden.lk", "STAFF");
	}

	@Test
	void addingABranchManagerAsksForABranchManagerAccount() throws Exception {
		String id = addManager("Nuwan Perera", "nuwan@spicegarden.lk", this.colombo);

		verify(this.accounts).save(UUID.fromString(id), "Nuwan Perera", "nuwan@spicegarden.lk", "BRANCH_MANAGER");
	}

	@Test
	void ifTheAccountIsRefusedTheEmployeeIsNotAdded() throws Exception {
		doThrow(ApiException.conflict("A ResolveX account with this email already exists.", "email")).when(this.accounts)
			.save(any(), any(), any(), any());

		postJson("/api/v1/employees", json("Kasun Silva", "kasun@spicegarden.lk", "Waiter / Waitress", this.colombo))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.errors.email").exists());

		send(get("/api/v1/employees")).andExpect(jsonPath("$.counts.all").value(0));
	}

	@Test
	void ifTheAccountServiceIsDownTheEmployeeIsNotAdded() throws Exception {
		doThrow(ApiException.serviceUnavailable("try again")).when(this.accounts).save(any(), any(), any(), any());

		postJson("/api/v1/employees", json("Kasun Silva", "kasun@spicegarden.lk", "Waiter / Waitress", this.colombo))
			.andExpect(status().isServiceUnavailable());

		send(get("/api/v1/employees")).andExpect(jsonPath("$.counts.all").value(0));
	}

	@Test
	void changingTheEmailOrRoleUpdatesTheAccountButAStatusChangeDoesNot() throws Exception {
		String id = addEmployee("Kasun Silva", "kasun@spicegarden.lk", "Waiter / Waitress", this.colombo);
		clearInvocations(this.accounts);

		patchJson("/api/v1/employees/" + id, "{\"status\":\"Inactive\"}").andExpect(status().isOk());
		verifyNoInteractions(this.accounts);

		patchJson("/api/v1/employees/" + id, "{\"email\":\"kasun.s@spicegarden.lk\"}").andExpect(status().isOk());
		verify(this.accounts).save(UUID.fromString(id), "Kasun Silva", "kasun.s@spicegarden.lk", "STAFF");

		patchJson("/api/v1/employees/" + id, "{\"designation\":\"Branch Manager\"}").andExpect(status().isOk());
		verify(this.accounts).save(UUID.fromString(id), "Kasun Silva", "kasun.s@spicegarden.lk", "BRANCH_MANAGER");
	}

	@Test
	void aReplacedManagerBecomesStaffAtTheAccountToo() throws Exception {
		String old = addManager("Nuwan Perera", "nuwan@spicegarden.lk", this.colombo);
		String next = addEmployee("Kasun Silva", "kasun@spicegarden.lk", "Waiter / Waitress", this.colombo);
		clearInvocations(this.accounts);

		patchJson("/api/v1/employees/" + next,
				"{\"designation\":\"Branch Manager\",\"replaceManager\":true,\"previousManagerDesignation\":\"Waiter / Waitress\"}")
			.andExpect(status().isOk());

		verify(this.accounts).save(UUID.fromString(next), "Kasun Silva", "kasun@spicegarden.lk", "BRANCH_MANAGER");
		verify(this.accounts).save(UUID.fromString(old), "Nuwan Perera", "nuwan@spicegarden.lk", "STAFF");
	}

	@Test
	void removingAnEmployeeDeletesTheirAccountAndIfThatFailsTheyStay() throws Exception {
		String id = addEmployee("Kasun Silva", "kasun@spicegarden.lk", "Waiter / Waitress", this.colombo);
		doThrow(ApiException.serviceUnavailable("try again")).when(this.accounts).remove(any());

		send(delete("/api/v1/employees/" + id)).andExpect(status().isServiceUnavailable());
		send(get("/api/v1/employees/" + id)).andExpect(status().isOk());

		doNothing().when(this.accounts).remove(any());
		send(delete("/api/v1/employees/" + id)).andExpect(status().isNoContent());
		verify(this.accounts, atLeastOnce()).remove(UUID.fromString(id));
		send(get("/api/v1/employees/" + id)).andExpect(status().isNotFound());
	}

	// ---- adding ----

	@Test
	void addingAnEmployeeGivesThemALevelFromTheirDesignation() throws Exception {
		postJson("/api/v1/employees", json("Kasun  Silva", "Kasun@SpiceGarden.lk", "Waiter / Waitress", this.colombo))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.name").value("Kasun Silva"))
			.andExpect(jsonPath("$.initials").value("KS"))
			.andExpect(jsonPath("$.email").value("kasun@spicegarden.lk"))
			.andExpect(jsonPath("$.designation").value("Waiter / Waitress"))
			.andExpect(jsonPath("$.level").value(1))
			.andExpect(jsonPath("$.branchName").value("Colombo Branch"))
			.andExpect(jsonPath("$.status").value("Active"))
			.andExpect(jsonPath("$.shift").value("In Shift"))
			.andExpect(jsonPath("$.openTickets").value(0))
			.andExpect(jsonPath("$.lastActiveAt").doesNotExist());
		addEmployee("Dilani Raj", "dilani@spicegarden.lk", "Head Waiter", this.colombo);
		send(get("/api/v1/employees").param("search", "dilani")).andExpect(jsonPath("$.items[0].level").value(2));
	}

	@Test
	void everyRuleIsCheckedOnTheServer() throws Exception {
		postJson("/api/v1/employees", "{}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.name").value("Enter the full name"))
			.andExpect(jsonPath("$.errors.email").value("Enter a valid work email"))
			.andExpect(jsonPath("$.errors.branchId").value("Choose a branch from your company"))
			.andExpect(jsonPath("$.errors.designation").value("Choose a designation from your hierarchy"));
		postJson("/api/v1/employees", json("A B", "a@b.lk", "Wizard", this.colombo))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.designation").value("Wizard is not in your hierarchy"));
		// "Host / Hostess" is defined but not placed on a level, so it cannot be given to anyone yet.
		postJson("/api/v1/employees", json("A B", "a@b.lk", "Host / Hostess", this.colombo)).andExpect(status().isBadRequest());
		// Branch Manager is not a designation: it is chosen with the Branch Manager option.
		postJson("/api/v1/employees", json("A B", "a@b.lk", "Branch Manager", this.colombo)).andExpect(status().isBadRequest());
		postJson("/api/v1/employees", json("A B", "a@b.lk", "Head Waiter", UUID.randomUUID().toString()))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.branchId").exists());
	}

	@Test
	void anEmailCanOnlyBeUsedOncePerCompany() throws Exception {
		addEmployee("One", "same@spicegarden.lk", "Head Waiter", this.colombo);
		postJson("/api/v1/employees", json("Two", "SAME@spicegarden.lk", "Head Waiter", this.kandy))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.errors.email").value("An employee with this email already exists."));
		asTenantAdmin(this.otherTenant);
		String otherBranch = addBranch("Galle Fort");
		addEmployee("Three", "same@spicegarden.lk", "Head Waiter", otherBranch);
	}

	@Test
	void aBranchManagerIsAddedWithoutADesignationAndASecondOneIsRefused() throws Exception {
		String manager = addManager("Ayesha Perera", "ayesha@spicegarden.lk", this.colombo);
		send(get("/api/v1/employees/" + manager))
			.andExpect(jsonPath("$.designation").value("Branch Manager"))
			// Three ordinary levels, so Branch Manager is level 4.
			.andExpect(jsonPath("$.level").value(4));
		postJson("/api/v1/employees", "{\"name\":\"Other\",\"email\":\"o@spicegarden.lk\",\"branchId\":\"" + this.colombo
				+ "\",\"branchManager\":true}")
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.errors.branchManager").value("Colombo Branch already has a Branch Manager"));

		// The branches screen now shows the manager and the staff.
		addEmployee("Kasun", "kasun@spicegarden.lk", "Head Waiter", this.colombo);
		send(get("/api/v1/branches").param("search", "colombo"))
			.andExpect(jsonPath("$.items[0].managerId").value(manager))
			.andExpect(jsonPath("$.items[0].manager.name").value("Ayesha Perera"))
			.andExpect(jsonPath("$.items[0].staffCount").value(2))
			.andExpect(jsonPath("$.counts.noManager").value(1));
		send(get("/api/v1/branches/" + this.colombo))
			.andExpect(jsonPath("$.manager.email").value("ayesha@spicegarden.lk"))
			.andExpect(jsonPath("$.detail.managerSince").isNotEmpty())
			.andExpect(jsonPath("$.branch.staffCount").value(2));
		send(get("/api/v1/branches").param("manager", manager)).andExpect(jsonPath("$.total").value(1));
	}

	// ---- reading ----

	@Test
	void theListFiltersSortsAndPages() throws Exception {
		String ayesha = addManager("Ayesha Perera", "ayesha@spicegarden.lk", this.colombo);
		addEmployee("Bimal Fernando", "bimal@spicegarden.lk", "Waiter / Waitress", this.colombo);
		addEmployee("Chamari Dias", "chamari@spicegarden.lk", "Head Waiter", this.kandy);
		String inactive = addEmployee("Dinesh Kumar", "dinesh@spicegarden.lk", "Floor Supervisor", this.kandy);
		patchJson("/api/v1/employees/" + inactive, "{\"status\":\"Inactive\"}").andExpect(status().isOk());

		send(get("/api/v1/employees").param("pageSize", "3"))
			.andExpect(jsonPath("$.items.length()").value(3))
			.andExpect(jsonPath("$.total").value(4))
			.andExpect(jsonPath("$.pageCount").value(2))
			.andExpect(jsonPath("$.counts.all").value(4))
			.andExpect(jsonPath("$.counts.active").value(3))
			.andExpect(jsonPath("$.counts.inactive").value(1))
			// Without a sort, the newest person is first.
			.andExpect(jsonPath("$.items[0].name").value("Dinesh Kumar"));
		send(get("/api/v1/employees").param("pageSize", "3").param("page", "2")).andExpect(jsonPath("$.items.length()").value(1));
		send(get("/api/v1/employees").param("sort", "name").param("direction", "desc"))
			.andExpect(jsonPath("$.items[0].name").value("Dinesh Kumar"))
			.andExpect(jsonPath("$.items[3].name").value("Ayesha Perera"));
		send(get("/api/v1/employees").param("sort", "level").param("direction", "desc"))
			.andExpect(jsonPath("$.items[0].name").value("Ayesha Perera"))
			.andExpect(jsonPath("$.items[3].name").value("Bimal Fernando"));
		send(get("/api/v1/employees").param("branchId", this.kandy))
			.andExpect(jsonPath("$.total").value(2))
			// The chips follow the branch, not the other filters.
			.andExpect(jsonPath("$.counts.all").value(2));
		send(get("/api/v1/employees").param("branchId", this.kandy).param("status", "Inactive"))
			.andExpect(jsonPath("$.total").value(1))
			.andExpect(jsonPath("$.counts.all").value(2));
		send(get("/api/v1/employees").param("designation", "Branch Manager"))
			.andExpect(jsonPath("$.total").value(1))
			.andExpect(jsonPath("$.items[0].id").value(ayesha));
		send(get("/api/v1/employees").param("level", "2")).andExpect(jsonPath("$.total").value(1));
		send(get("/api/v1/employees").param("search", "CHAMARI")).andExpect(jsonPath("$.total").value(1));
		send(get("/api/v1/employees").param("search", "spicegarden")).andExpect(jsonPath("$.total").value(4));
		send(get("/api/v1/employees").param("branchId", "not-an-id")).andExpect(jsonPath("$.total").value(0));
	}

	@Test
	void theReferenceListsForTheForms() throws Exception {
		addManager("Ayesha Perera", "ayesha@spicegarden.lk", this.colombo);
		send(get("/api/v1/branch-options"))
			.andExpect(jsonPath("$.length()").value(2))
			.andExpect(jsonPath("$[0].name").value("Colombo Branch"))
			.andExpect(jsonPath("$[0].managerName").value("Ayesha Perera"))
			.andExpect(jsonPath("$[1].managerId").doesNotExist());
		send(get("/api/v1/hierarchy/eligible"))
			.andExpect(jsonPath("$.groups.length()").value(3))
			.andExpect(jsonPath("$.groups[0].level").value(3))
			.andExpect(jsonPath("$.groups[0].designations[0]").value("Floor Supervisor"))
			.andExpect(jsonPath("$.unusedCount").value(7));
	}

	@Test
	void theProfileHasTheEmployeeAndFiguresTheTicketServiceWillFill() throws Exception {
		String id = addEmployee("Bimal Fernando", "bimal@spicegarden.lk", "Waiter / Waitress", this.colombo);
		send(get("/api/v1/employees/" + id + "/profile"))
			.andExpect(jsonPath("$.employee.name").value("Bimal Fernando"))
			.andExpect(jsonPath("$.slaMet").value("—"))
			.andExpect(jsonPath("$.complaints.length()").value(0));
	}

	// ---- the hierarchy and the employees ----

	@Test
	void movingADesignationOutOfTheHierarchyFlagsTheEmployeeWithoutChangingThem() throws Exception {
		addEmployee("Bimal Fernando", "bimal@spicegarden.lk", "Waiter / Waitress", this.colombo);
		send(get("/api/v1/hierarchy")).andExpect(jsonPath("$.employeeCounts['Waiter / Waitress']").value(1));

		// Level 1 loses "Waiter / Waitress" (it becomes unused); everything else stays.
		String changed = """
				{"levels":[
				  {"level":3,"name":"Supervisors","reserved":false,"designations":["Floor Supervisor"]},
				  {"level":2,"name":"Team Leads","reserved":false,"designations":["Head Waiter"]},
				  {"level":1,"name":"Team Members","reserved":false,"designations":["Busser / Table Cleaner"]}
				],"unused":["Waiter / Waitress"]}
				""";
		send(put("/api/v1/hierarchy").contentType(MediaType.APPLICATION_JSON).content(changed)).andExpect(status().isOk());

		send(get("/api/v1/employees"))
			.andExpect(jsonPath("$.items[0].designation").value("Waiter / Waitress"))
			.andExpect(jsonPath("$.items[0].level").doesNotExist())
			.andExpect(jsonPath("$.needsDesignation.length()").value(1));
		// They cannot be reassigned to a designation that is not placed, but can to one that is.
		String id = JsonPath.read(send(get("/api/v1/employees")).andReturn().getResponse().getContentAsString(),
				"$.items[0].id");
		patchJson("/api/v1/employees/" + id, "{\"designation\":\"Waiter / Waitress\",\"name\":\"Bimal F\"}")
			.andExpect(status().isOk());
		patchJson("/api/v1/employees/" + id, "{\"designation\":\"Barista\"}").andExpect(status().isBadRequest());
		patchJson("/api/v1/employees/" + id, "{\"designation\":\"Head Waiter\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.level").value(2));
		send(get("/api/v1/employees")).andExpect(jsonPath("$.needsDesignation.length()").value(0));
	}

	// ---- changing ----

	@Test
	void anEmployeeCanBeChangedWithoutSendingEverything() throws Exception {
		String id = addEmployee("Bimal Fernando", "bimal@spicegarden.lk", "Waiter / Waitress", this.colombo);
		patchJson("/api/v1/employees/" + id,
				"{\"name\":\"Bimal  F.\",\"designation\":\"Head Waiter\",\"branchId\":\"" + this.kandy + "\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("Bimal F."))
			.andExpect(jsonPath("$.designation").value("Head Waiter"))
			.andExpect(jsonPath("$.branchName").value("Kandy Branch"))
			.andExpect(jsonPath("$.email").value("bimal@spicegarden.lk"));
		patchJson("/api/v1/employees/" + id, "{\"status\":\"Inactive\"}")
			.andExpect(jsonPath("$.status").value("Inactive"))
			.andExpect(jsonPath("$.shift").doesNotExist());
		patchJson("/api/v1/employees/" + id, "{\"status\":\"Active\"}").andExpect(jsonPath("$.shift").value("In Shift"));
		patchJson("/api/v1/employees/" + id, "{\"name\":\" \",\"email\":\"nope\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.name").value("Enter the full name"))
			.andExpect(jsonPath("$.errors.email").value("Enter a valid work email"));
		addEmployee("Other", "other@spicegarden.lk", "Head Waiter", this.colombo);
		patchJson("/api/v1/employees/" + id, "{\"email\":\"OTHER@spicegarden.lk\"}").andExpect(status().isConflict());
		// Keeping their own email (in other letters) is fine.
		patchJson("/api/v1/employees/" + id, "{\"email\":\"BIMAL@spicegarden.lk\"}").andExpect(status().isOk());
	}

	@Test
	void makingSomeoneBranchManagerReplacesTheCurrentOneOnlyOnPurpose() throws Exception {
		String ayesha = addManager("Ayesha Perera", "ayesha@spicegarden.lk", this.colombo);
		String bimal = addEmployee("Bimal Fernando", "bimal@spicegarden.lk", "Waiter / Waitress", this.colombo);

		patchJson("/api/v1/employees/" + bimal, "{\"designation\":\"Branch Manager\"}")
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.errors.branchManager").value("Colombo Branch already has a Branch Manager"));
		patchJson("/api/v1/employees/" + bimal, "{\"designation\":\"Branch Manager\",\"replaceManager\":true}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.designation").exists());
		patchJson("/api/v1/employees/" + bimal,
				"{\"designation\":\"Branch Manager\",\"replaceManager\":true,\"previousManagerDesignation\":\"Head Waiter\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.designation").value("Branch Manager"))
			.andExpect(jsonPath("$.level").value(4));

		send(get("/api/v1/employees/" + ayesha))
			.andExpect(jsonPath("$.designation").value("Head Waiter"))
			.andExpect(jsonPath("$.level").value(2));
		send(get("/api/v1/branches/" + this.colombo)).andExpect(jsonPath("$.branch.managerId").value(bimal));
	}

	@Test
	void steppingDownLeavesTheBranchUnassignedAndNeedsADesignation() throws Exception {
		String ayesha = addManager("Ayesha Perera", "ayesha@spicegarden.lk", this.colombo);
		patchJson("/api/v1/employees/" + ayesha, "{\"name\":\"Ayesha P\"}").andExpect(status().isOk());
		patchJson("/api/v1/employees/" + ayesha, "{\"designation\":\"Head Waiter\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.level").value(2));
		send(get("/api/v1/branches/" + this.colombo)).andExpect(jsonPath("$.branch.managerId").doesNotExist());
		send(get("/api/v1/branches").param("status", "No manager")).andExpect(jsonPath("$.total").value(2));
		String again = addManager("New Manager", "new@spicegarden.lk", this.colombo);
		patchJson("/api/v1/employees/" + again, "{\"designation\":\"\"}").andExpect(status().isBadRequest());
	}

	@Test
	void aBranchManagerCanMoveToAnotherBranch() throws Exception {
		String ayesha = addManager("Ayesha Perera", "ayesha@spicegarden.lk", this.colombo);
		patchJson("/api/v1/employees/" + ayesha, "{\"designation\":\"Branch Manager\",\"branchId\":\"" + this.kandy + "\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.branchName").value("Kandy Branch"));
		send(get("/api/v1/branches/" + this.colombo)).andExpect(jsonPath("$.branch.managerId").doesNotExist());
		send(get("/api/v1/branches/" + this.kandy)).andExpect(jsonPath("$.branch.managerId").value(ayesha));
	}

	// ---- removing and isolation ----

	@Test
	void removingAnEmployeeKeepsTheirHistoryButFreesTheirEmail() throws Exception {
		String id = addEmployee("Bimal Fernando", "bimal@spicegarden.lk", "Waiter / Waitress", this.colombo);
		send(delete("/api/v1/employees/" + id)).andExpect(status().isNoContent());
		send(get("/api/v1/employees/" + id)).andExpect(status().isNotFound());
		send(get("/api/v1/employees")).andExpect(jsonPath("$.total").value(0));
		send(delete("/api/v1/employees/" + id)).andExpect(status().isNotFound());
		// The row is still there, marked as removed.
		assertEquals(1, this.jdbc.queryForObject("select count(*) from employees where id = ?::uuid and removed_at is not null",
				Integer.class, id));
		addEmployee("Bimal Again", "bimal@spicegarden.lk", "Waiter / Waitress", this.colombo);
	}

	@Test
	void removingTheBranchManagerLeavesTheBranchUnassigned() throws Exception {
		String ayesha = addManager("Ayesha Perera", "ayesha@spicegarden.lk", this.colombo);
		send(delete("/api/v1/employees/" + ayesha)).andExpect(status().isNoContent());
		send(get("/api/v1/branches/" + this.colombo)).andExpect(jsonPath("$.branch.managerId").doesNotExist());
		addManager("New Manager", "new@spicegarden.lk", this.colombo);
	}

	@Test
	void anotherCompanyCanNeverSeeOrChangeAnEmployee() throws Exception {
		String id = addEmployee("Bimal Fernando", "bimal@spicegarden.lk", "Waiter / Waitress", this.colombo);
		asTenantAdmin(this.otherTenant);
		send(get("/api/v1/employees/" + id)).andExpect(status().isNotFound());
		send(get("/api/v1/employees/" + id + "/profile")).andExpect(status().isNotFound());
		patchJson("/api/v1/employees/" + id, "{\"name\":\"Mine now\"}").andExpect(status().isNotFound());
		send(delete("/api/v1/employees/" + id)).andExpect(status().isNotFound());
		send(get("/api/v1/employees")).andExpect(jsonPath("$.total").value(0));
		// Nor can they put someone into the first company's branch.
		postJson("/api/v1/employees", json("X Y", "x@y.lk", "Head Waiter", this.colombo)).andExpect(status().isBadRequest());
		send(get("/api/v1/employees/not-an-id")).andExpect(status().isNotFound());
	}

}
