package com.resolvex.org.hierarchy;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.resolvex.org.identity.Caller;
import com.resolvex.org.identity.TenantServiceClient;

/**
 * The whole request path with the real security setup and the real database. Seeding a company's first hierarchy
 * commits in its own transaction, so this test class does not roll back: it removes what it created instead.
 */
@SpringBootTest
@AutoConfigureMockMvc
class HierarchyApiTests {

	private final UUID tenant = UUID.randomUUID();

	private final UUID otherTenant = UUID.randomUUID();

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private HierarchyLevelRepository levels;

	@Autowired
	private DesignationRepository designations;

	@Autowired
	private PlatformTransactionManager transactions;

	@MockitoBean
	private JwtDecoder jwtDecoder;

	@MockitoBean
	private TenantServiceClient tenantService;

	@BeforeEach
	void aVerifiedTokenOfATenantAdmin() {
		when(this.jwtDecoder.decode(any())).thenReturn(Jwt.withTokenValue("token")
			.header("alg", "RS256")
			.subject("admin-sub")
			.issuedAt(Instant.now())
			.expiresAt(Instant.now().plusSeconds(600))
			.build());
		asTenantAdmin(this.tenant);
	}

	@AfterEach
	void removeWhatWasCreated() {
		new TransactionTemplate(this.transactions).executeWithoutResult((status) -> {
			for (UUID id : new UUID[] { this.tenant, this.otherTenant }) {
				this.designations.deleteAll(this.designations.findByTenantId(id));
				this.levels.deleteAllForTenant(id);
			}
		});
	}

	private void asTenantAdmin(UUID id) {
		when(this.tenantService.whoIs(any(), any()))
			.thenReturn(new Caller("admin-sub", "admin@spicegarden.lk", "Admin", id, "TENANT_ADMIN", true));
	}

	private ResultActions send(MockHttpServletRequestBuilder request) throws Exception {
		return this.mockMvc.perform(request.header("Authorization", "Bearer token"));
	}

	private ResultActions save(String json) throws Exception {
		return send(put("/api/v1/hierarchy").contentType(MediaType.APPLICATION_JSON).content(json));
	}

	/** Three ordinary levels as the web app sends them (the reserved ones are sent too, and ignored). */
	private static final String VALID = """
			{"levels":[
			  {"level":5,"name":"Tenant Admin","reserved":true,"designations":[]},
			  {"level":4,"name":"Branch Manager","reserved":true,"designations":["Branch Manager"]},
			  {"level":3,"name":"Supervisors","reserved":false,"designations":["Floor Supervisor"]},
			  {"level":2,"name":"Team Leads","reserved":false,"designations":["Head Waiter","Head Chef / Kitchen Manager","Cleaning Supervisor","Delivery Supervisor"]},
			  {"level":1,"name":"Team Members","reserved":false,"designations":["Waiter / Waitress","Busser / Table Cleaner","Cashier / POS Operator","Cleaner / Housekeeper","Delivery Rider / Driver","General Chef / Line Cook"]}
			],"unused":["Host / Hostess","Bartender","Barista","Security Guard","Bar Supervisor","Assistant Branch Manager","Security Supervisor / Chief Security Officer"]}
			""";

	@Test
	void whoMayRead() throws Exception {
		this.mockMvc.perform(get("/api/v1/hierarchy")).andExpect(status().isUnauthorized());
		when(this.tenantService.whoIs(any(), any()))
			.thenReturn(new Caller("admin-sub", "m@spicegarden.lk", "Manager", this.tenant, "BRANCH_MANAGER", true));
		send(get("/api/v1/hierarchy")).andExpect(status().isForbidden());
	}

	@Test
	void aNewCompanyStartsWithTheStandardRestaurantHierarchy() throws Exception {
		send(get("/api/v1/hierarchy"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.levels.length()").value(5))
			.andExpect(jsonPath("$.levels[0].level").value(5))
			.andExpect(jsonPath("$.levels[0].name").value("Tenant Admin"))
			.andExpect(jsonPath("$.levels[0].reserved").value(true))
			.andExpect(jsonPath("$.levels[1].level").value(4))
			.andExpect(jsonPath("$.levels[1].designations[0]").value("Branch Manager"))
			.andExpect(jsonPath("$.levels[2].name").value("Supervisors"))
			.andExpect(jsonPath("$.levels[2].designations[0]").value("Floor Supervisor"))
			.andExpect(jsonPath("$.levels[3].designations[0]").value("Head Waiter"))
			.andExpect(jsonPath("$.levels[4].level").value(1))
			.andExpect(jsonPath("$.levels[4].designations.length()").value(6))
			.andExpect(jsonPath("$.levels[4].designations[0]").value("Waiter / Waitress"))
			.andExpect(jsonPath("$.unused.length()").value(7))
			.andExpect(jsonPath("$.unused[0]").value("Host / Hostess"));
		// Reading again does not create a second copy.
		send(get("/api/v1/hierarchy")).andExpect(jsonPath("$.unused.length()").value(7));
		org.junit.jupiter.api.Assertions.assertEquals(18, this.designations.countByTenantId(this.tenant));
	}

	@Test
	void theSameHierarchyCanBeSavedBackUnchanged() throws Exception {
		save(VALID)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.levels.length()").value(5))
			.andExpect(jsonPath("$.unused.length()").value(7));
	}

	@Test
	void savingReplacesLevelsNamesPlacementsAndTheUnusedList() throws Exception {
		String changed = """
				{"levels":[
				  {"level":4,"name":"Shift Leads","reserved":false,"designations":["Floor Supervisor"]},
				  {"level":3,"name":"Team Leads","reserved":false,"designations":["Head Waiter","Head Chef / Kitchen Manager"]},
				  {"level":2,"name":"Seniors","reserved":false,"designations":["Cleaning Supervisor","Delivery Supervisor","Cashier / POS Operator"]},
				  {"level":1,"name":"Team Members","reserved":false,"designations":["Waiter / Waitress","Busser / Table Cleaner","Cleaner / Housekeeper","Delivery Rider / Driver","General Chef / Line Cook","Host / Hostess"]}
				],"unused":["Barista","Bartender","Security Guard","Bar Supervisor","Assistant Branch Manager","Security Supervisor / Chief Security Officer"]}
				""";
		save(changed)
			.andExpect(status().isOk())
			// Four ordinary levels, so Branch Manager is level 5 and Tenant Admin level 6.
			.andExpect(jsonPath("$.levels.length()").value(6))
			.andExpect(jsonPath("$.levels[0].level").value(6))
			.andExpect(jsonPath("$.levels[1].level").value(5))
			.andExpect(jsonPath("$.levels[2].name").value("Shift Leads"));

		send(get("/api/v1/hierarchy"))
			.andExpect(jsonPath("$.levels[4].name").value("Seniors"))
			.andExpect(jsonPath("$.levels[4].designations[2]").value("Cashier / POS Operator"))
			.andExpect(jsonPath("$.levels[5].designations[5]").value("Host / Hostess"))
			// The unused list keeps the order that was sent.
			.andExpect(jsonPath("$.unused[0]").value("Barista"))
			.andExpect(jsonPath("$.unused.length()").value(6));
		org.junit.jupiter.api.Assertions.assertEquals(18, this.designations.countByTenantId(this.tenant));
	}

	@Test
	void aDesignationLeftOutOfEveryLevelBecomesUnused() throws Exception {
		String smaller = """
				{"levels":[
				  {"level":1,"name":"Everyone","reserved":false,"designations":["Waiter / Waitress","Head Waiter"]}
				],"unused":[]}
				""";
		save(smaller)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.levels.length()").value(3))
			.andExpect(jsonPath("$.levels[0].level").value(3))
			.andExpect(jsonPath("$.unused.length()").value(16));
	}

	@Test
	void everyRuleIsCheckedAndNothingChangesWhenOneFails() throws Exception {
		String broken = """
				{"levels":[
				  {"level":1,"name":"Team Members","reserved":false,"designations":["Waiter / Waitress","Head Waiter"]},
				  {"level":3,"name":" ","reserved":false,"designations":["Head Waiter"]},
				  {"level":4,"name":"Empty","reserved":false,"designations":[]},
				  {"level":5,"name":"Top","reserved":false,"designations":["Branch Manager","Made Up Role"]}
				],"unused":[]}
				""";
		save(broken)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").value("Invalid configurations can’t be saved"))
			.andExpect(jsonPath("$.errors.levels").value("Levels must run 1 to 4 with no gaps"))
			.andExpect(jsonPath("$.errors.['level-3']").value("Level 3 needs a name"))
			.andExpect(jsonPath("$.errors.['level-4']").value("Level 4 has no designations — assign one or remove the level"))
			.andExpect(jsonPath("$.errors.['designation-Branch Manager']").exists())
			.andExpect(jsonPath("$.errors.['designation-Made Up Role']").exists())
			.andExpect(jsonPath("$.errors.['designation-Head Waiter']").exists());

		// Still the standard hierarchy.
		send(get("/api/v1/hierarchy")).andExpect(jsonPath("$.levels.length()").value(5));
	}

	@Test
	void levelOneMustExist() throws Exception {
		save("{\"levels\":[{\"level\":2,\"name\":\"A\",\"reserved\":false,\"designations\":[\"Head Waiter\"]}],\"unused\":[]}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.levels").value("Level 1 must exist and be the lowest level"));
		save("{\"levels\":[],\"unused\":[]}").andExpect(status().isBadRequest());
		save("{}").andExpect(status().isBadRequest());
	}

	@Test
	void aDesignationOnTwoLevelsIsRefused() throws Exception {
		save("""
				{"levels":[
				  {"level":1,"name":"A","reserved":false,"designations":["Waiter / Waitress"]},
				  {"level":2,"name":"B","reserved":false,"designations":["waiter / waitress"]}
				],"unused":[]}
				""")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.['designation-Waiter / Waitress']").value("Waiter / Waitress is on more than one level"));
	}

	@Test
	void eachCompanyHasItsOwnHierarchy() throws Exception {
		save("{\"levels\":[{\"level\":1,\"name\":\"Only\",\"reserved\":false,\"designations\":[\"Waiter / Waitress\"]}],\"unused\":[]}")
			.andExpect(status().isOk());
		asTenantAdmin(this.otherTenant);
		send(get("/api/v1/hierarchy"))
			.andExpect(jsonPath("$.levels.length()").value(5))
			.andExpect(jsonPath("$.levels[4].name").value("Team Members"));
	}

}
