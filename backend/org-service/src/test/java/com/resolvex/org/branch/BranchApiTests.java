package com.resolvex.org.branch;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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

import com.resolvex.org.identity.Caller;
import com.resolvex.org.identity.IdentityUnavailableException;
import com.resolvex.org.identity.TenantServiceClient;

/**
 * The whole request path with the real security setup and the real database. Only the token check and the call to
 * tenant-service are replaced: there are no real Asgardeo tokens or tenant-service in a test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BranchApiTests {

	private static final UUID TENANT = UUID.randomUUID();

	private static final UUID OTHER_TENANT = UUID.randomUUID();

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private BranchRepository branches;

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
		asTenantAdmin(TENANT);
	}

	private void asTenantAdmin(UUID tenant) {
		when(this.tenantService.whoIs(any(), any()))
			.thenReturn(new Caller("admin-sub", "admin@spicegarden.lk", "Admin", tenant, "TENANT_ADMIN", true));
	}

	private ResultActions send(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request)
			throws Exception {
		return this.mockMvc.perform(request.header("Authorization", "Bearer token"));
	}

	private static final String COLOMBO = """
			{"name":"Colombo Branch","address":"42 Galle Rd, Colombo 03","phone":"+94 11 234 5678","email":"colombo@spicegarden.lk"}
			""";

	private String add(String name) throws Exception {
		String body = """
				{"name":"%s","address":"Some Road","phone":"+94 11 234 5678","email":"x@spicegarden.lk"}
				""".formatted(name);
		String response = send(post("/api/v1/branches").contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return com.jayway.jsonpath.JsonPath.read(response, "$.id");
	}

	// ---- who may call ----

	@Test
	void withoutATokenTheAnswerIs401InTheSharedErrorShape() throws Exception {
		this.mockMvc.perform(get("/api/v1/branches"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.status").value(401))
			.andExpect(jsonPath("$.message").value("Not signed in"));
	}

	@Test
	void aBranchManagerIsRefused() throws Exception {
		when(this.tenantService.whoIs(any(), any()))
			.thenReturn(new Caller("admin-sub", "m@spicegarden.lk", "Manager", TENANT, "BRANCH_MANAGER", true));
		send(get("/api/v1/branches")).andExpect(status().isForbidden()).andExpect(jsonPath("$.status").value(403));
	}

	@Test
	void someoneWithoutACompanyIsRefused() throws Exception {
		when(this.tenantService.whoIs(any(), any()))
			.thenReturn(new Caller("admin-sub", "g@gmail.com", "Google User", null, null, false));
		send(get("/api/v1/branches")).andExpect(status().isForbidden());
	}

	@Test
	void anAdminOfATenantThatIsNotVerifiedYetIsRefused() throws Exception {
		when(this.tenantService.whoIs(any(), any()))
			.thenReturn(new Caller("admin-sub", "a@new.lk", "New Admin", TENANT, "TENANT_ADMIN", false));
		send(get("/api/v1/branches")).andExpect(status().isForbidden());
	}

	@Test
	void whenTenantServiceIsDownTheAnswerIs503NotAnInvalidSession() throws Exception {
		when(this.tenantService.whoIs(any(), any()))
			.thenThrow(new IdentityUnavailableException("down", new RuntimeException("down")));
		send(get("/api/v1/branches")).andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.status").value(503));
	}

	// ---- add, read, change ----

	@Test
	void addingABranchReturnsItAsActiveAndUnassigned() throws Exception {
		send(post("/api/v1/branches").contentType(MediaType.APPLICATION_JSON).content(COLOMBO))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.id").isNotEmpty())
			.andExpect(jsonPath("$.name").value("Colombo Branch"))
			.andExpect(jsonPath("$.status").value("Active"))
			.andExpect(jsonPath("$.managerId").doesNotExist())
			.andExpect(jsonPath("$.staffCount").value(0));
	}

	@Test
	void aBranchCanBeAddedAsInactive() throws Exception {
		send(post("/api/v1/branches").contentType(MediaType.APPLICATION_JSON).content(
				"{\"name\":\"Matara\",\"address\":\"Beach Rd, Matara\",\"phone\":\"+94 41 222 6677\",\"email\":\"m@spicegarden.lk\",\"status\":\"Inactive\"}"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.status").value("Inactive"));
	}

	@Test
	void everyRuleIsCheckedOnTheServerWithTheMessagesTheFormShows() throws Exception {
		send(post("/api/v1/branches").contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.name").value("Enter the branch name"))
			.andExpect(jsonPath("$.errors.address").value("Enter the branch address"))
			.andExpect(jsonPath("$.errors.phone").value("Enter a phone number"))
			.andExpect(jsonPath("$.errors.email").value("Enter the branch email"));
		send(post("/api/v1/branches").contentType(MediaType.APPLICATION_JSON).content(
				"{\"name\":\"A\",\"address\":\"B\",\"phone\":\"abc\",\"email\":\"not-an-email\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.phone").value("Enter a valid phone number"))
			.andExpect(jsonPath("$.errors.email").value("Enter a valid email"));
	}

	@Test
	void aSecondBranchWithTheSameNameIsRefusedWhateverTheLetterCase() throws Exception {
		add("Kandy Branch");
		send(post("/api/v1/branches").contentType(MediaType.APPLICATION_JSON).content(
				"{\"name\":\"  kandy   BRANCH \",\"address\":\"B\",\"phone\":\"+94 81 222 3344\",\"email\":\"k@spicegarden.lk\"}"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.errors.name").value("A branch with this name already exists."));
	}

	@Test
	void twoCompaniesMayUseTheSameBranchName() throws Exception {
		add("Galle Fort");
		asTenantAdmin(OTHER_TENANT);
		add("Galle Fort");
	}

	@Test
	void aBranchCanBeChangedWithoutSendingEverything() throws Exception {
		String id = add("Negombo Beach");
		send(patch("/api/v1/branches/" + id).contentType(MediaType.APPLICATION_JSON).content(
				"{\"address\":\"Lewis Pl, Negombo\",\"status\":\"Inactive\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("Negombo Beach"))
			.andExpect(jsonPath("$.address").value("Lewis Pl, Negombo"))
			.andExpect(jsonPath("$.status").value("Inactive"));
	}

	@Test
	void aChangeIsCheckedAndCannotTakeAnotherBranchsName() throws Exception {
		add("Matara");
		String id = add("Galle Fort");
		send(patch("/api/v1/branches/" + id).contentType(MediaType.APPLICATION_JSON).content("{\"phone\":\"12\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.phone").value("Enter a valid phone number"));
		send(patch("/api/v1/branches/" + id).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"matara\"}"))
			.andExpect(status().isConflict());
		// Keeping its own name (even in other letters) is fine.
		send(patch("/api/v1/branches/" + id).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"GALLE FORT\"}"))
			.andExpect(status().isOk());
	}

	@Test
	void theDetailScreenGetsTheBranchAndFiguresOtherServicesWillFillIn() throws Exception {
		String id = add("Colombo Branch");
		send(get("/api/v1/branches/" + id))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.branch.name").value("Colombo Branch"))
			.andExpect(jsonPath("$.manager").doesNotExist())
			.andExpect(jsonPath("$.detail.createdAt").isNotEmpty())
			.andExpect(jsonPath("$.detail.qrCodes").value(0))
			.andExpect(jsonPath("$.detail.openComplaints").value(0));
	}

	// ---- tenant isolation ----

	@Test
	void anotherCompanysBranchIsNeverVisibleOrChangeable() throws Exception {
		String id = add("Secret Branch");
		asTenantAdmin(OTHER_TENANT);
		send(get("/api/v1/branches/" + id)).andExpect(status().isNotFound());
		send(patch("/api/v1/branches/" + id).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Mine now\"}"))
			.andExpect(status().isNotFound());
		send(get("/api/v1/branches"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.total").value(0))
			.andExpect(jsonPath("$.counts.all").value(0));
	}

	@Test
	void theTenantIsNeverTakenFromTheRequestBody() throws Exception {
		String id = com.jayway.jsonpath.JsonPath.read(
				send(post("/api/v1/branches").contentType(MediaType.APPLICATION_JSON).content(
						"{\"tenantId\":\"" + OTHER_TENANT + "\",\"name\":\"Mine\",\"address\":\"B\",\"phone\":\"+94 11 234 5678\",\"email\":\"a@b.lk\"}"))
					.andReturn().getResponse().getContentAsString(),
				"$.id");
		org.junit.jupiter.api.Assertions.assertEquals(TENANT, this.branches.findById(UUID.fromString(id)).orElseThrow().getTenantId());
	}

	@Test
	void anIdThatIsNotAnIdIsJustNotFound() throws Exception {
		send(get("/api/v1/branches/not-an-id")).andExpect(status().isNotFound());
	}

	// ---- list ----

	@Test
	void theListHasPagesSearchStatusAndTheChipCounts() throws Exception {
		for (String name : new String[] { "Colombo Branch", "Kandy Branch", "Galle Fort", "Negombo Beach", "Matara" }) {
			add(name);
		}
		send(patch("/api/v1/branches/" + add("Nuwara Eliya")).contentType(MediaType.APPLICATION_JSON)
			.content("{\"status\":\"Inactive\"}")).andExpect(status().isOk());

		send(get("/api/v1/branches").param("pageSize", "4"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items.length()").value(4))
			.andExpect(jsonPath("$.items[0].name").value("Colombo Branch"))
			.andExpect(jsonPath("$.items[0].manager").doesNotExist())
			.andExpect(jsonPath("$.total").value(6))
			.andExpect(jsonPath("$.pageCount").value(2))
			.andExpect(jsonPath("$.counts.all").value(6))
			.andExpect(jsonPath("$.counts.active").value(5))
			.andExpect(jsonPath("$.counts.inactive").value(1))
			.andExpect(jsonPath("$.counts.noManager").value(6));
		send(get("/api/v1/branches").param("pageSize", "4").param("page", "2"))
			.andExpect(jsonPath("$.items.length()").value(2));
		send(get("/api/v1/branches").param("status", "Inactive"))
			.andExpect(jsonPath("$.total").value(1))
			.andExpect(jsonPath("$.items[0].name").value("Nuwara Eliya"));
		send(get("/api/v1/branches").param("status", "No manager")).andExpect(jsonPath("$.total").value(6));
		send(get("/api/v1/branches").param("manager", "assigned")).andExpect(jsonPath("$.total").value(0));
		send(get("/api/v1/branches").param("manager", "none")).andExpect(jsonPath("$.total").value(6));
		send(get("/api/v1/branches").param("search", "GALLE"))
			.andExpect(jsonPath("$.total").value(1))
			.andExpect(jsonPath("$.items[0].name").value("Galle Fort"));
		// "%" and "_" are plain characters in a search, not wildcards.
		send(get("/api/v1/branches").param("search", "%")).andExpect(jsonPath("$.total").value(0));
	}

	@Test
	void anEmptyListStillHasOnePage() throws Exception {
		send(get("/api/v1/branches"))
			.andExpect(jsonPath("$.items.length()").value(0))
			.andExpect(jsonPath("$.pageCount").value(1));
	}

}
