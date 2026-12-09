package com.resolvex.feedback.qr;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;
import com.resolvex.feedback.common.ApiException;
import com.resolvex.feedback.form.FeedbackForm;
import com.resolvex.feedback.form.FeedbackFormRepository;
import com.resolvex.feedback.form.FormQuestion;
import com.resolvex.feedback.form.FormStatus;
import com.resolvex.feedback.form.FormVersion;
import com.resolvex.feedback.form.FormVersionRepository;
import com.resolvex.feedback.identity.Caller;
import com.resolvex.feedback.identity.OrgServiceClient;
import com.resolvex.feedback.identity.OrgServiceClient.MyBranch;
import com.resolvex.feedback.identity.TenantServiceClient;

/**
 * QR codes through the whole request path with the real security setup and the real database. Only the token check
 * and the calls to tenant-service and org-service are replaced. Each test rolls back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class QrApiTests {

	private static final UUID TENANT = UUID.randomUUID();

	private static final UUID OTHER_TENANT = UUID.randomUUID();

	private static final UUID COLOMBO = UUID.randomUUID();

	private static final UUID KANDY = UUID.randomUUID();

	private static final List<FormQuestion> QUESTIONS = List
		.of(new FormQuestion("q1", "rating", "How was your visit today?", true, true, List.of()));

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private FeedbackFormRepository forms;

	@Autowired
	private FormVersionRepository versions;

	@Autowired
	private QrCodeRepository codes;

	@MockitoBean
	private JwtDecoder jwtDecoder;

	@MockitoBean
	private TenantServiceClient tenantService;

	@MockitoBean
	private OrgServiceClient orgService;

	@BeforeEach
	void aVerifiedToken() {
		when(this.jwtDecoder.decode(any())).thenReturn(Jwt.withTokenValue("token")
			.header("alg", "RS256")
			.subject("caller-sub")
			.issuedAt(Instant.now())
			.expiresAt(Instant.now().plusSeconds(600))
			.build());
		asManagerOf(COLOMBO, "Colombo");
	}

	// ---- who is calling ----

	private void asManagerOf(UUID branchId, String branchName) {
		when(this.tenantService.whoIs(any(), any()))
			.thenReturn(new Caller("caller-sub", "ayesha@spicegarden.lk", "Ayesha", TENANT, "BRANCH_MANAGER", true));
		when(this.orgService.myBranch(any())).thenReturn(new MyBranch(branchId.toString(), branchName, "Active"));
	}

	private void asTenantAdmin(UUID tenant) {
		when(this.tenantService.whoIs(any(), any()))
			.thenReturn(new Caller("caller-sub", "admin@spicegarden.lk", "Admin", tenant, "TENANT_ADMIN", true));
	}

	private void asStaff() {
		when(this.tenantService.whoIs(any(), any()))
			.thenReturn(new Caller("caller-sub", "staff@spicegarden.lk", "Staff", TENANT, "STAFF", true));
	}

	private ResultActions send(MockHttpServletRequestBuilder request) throws Exception {
		return this.mockMvc.perform(request.header("Authorization", "Bearer token"));
	}

	// ---- fixtures written straight to the database ----

	private FeedbackForm liveForm(UUID tenant, String name) {
		FeedbackForm form = this.forms.saveAndFlush(new FeedbackForm(UUID.randomUUID(), tenant, Instant.now()));
		FormVersion version = this.versions
			.saveAndFlush(FormVersion.draft(form.getId(), tenant, 1, name, QUESTIONS, Instant.now()));
		version.publish(Instant.now());
		this.versions.saveAndFlush(version);
		return form;
	}

	private FeedbackForm draftOnlyForm(UUID tenant, String name) {
		FeedbackForm form = this.forms.saveAndFlush(new FeedbackForm(UUID.randomUUID(), tenant, Instant.now()));
		this.versions.saveAndFlush(FormVersion.draft(form.getId(), tenant, 1, name, QUESTIONS, Instant.now()));
		return form;
	}

	private QrCode code(UUID tenant, FeedbackForm form, UUID branch, String branchName, String displayId, String name) {
		return this.codes.saveAndFlush(new QrCode(UUID.randomUUID(), tenant, displayId, name, form.getId(), branch,
				branchName, "code-" + UUID.randomUUID().toString().replace("-", ""), "sub", "Ayesha", "Branch Manager",
				Instant.now()));
	}

	private String generate(FeedbackForm form, String name) throws Exception {
		String response = send(post("/api/v1/qr-codes").contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"" + name + "\",\"formId\":\"" + form.getId() + "\"}"))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return JsonPath.read(response, "$.qr.id");
	}

	// ---- generating ----

	@Test
	void aBranchManagerGeneratesACodeForTheirOwnBranch() throws Exception {
		FeedbackForm form = liveForm(TENANT, "Guest feedback");

		send(post("/api/v1/qr-codes").contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"  Dining Area \",\"formId\":\"" + form.getId() + "\"}"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.qr.code").value("QR-COL-0001"))
			.andExpect(jsonPath("$.qr.name").value("Dining Area"))
			.andExpect(jsonPath("$.qr.branch").value("Colombo"))
			.andExpect(jsonPath("$.qr.branchId").value(COLOMBO.toString()))
			.andExpect(jsonPath("$.qr.form").value("Guest feedback"))
			.andExpect(jsonPath("$.qr.formVersion").value("v1"))
			.andExpect(jsonPath("$.qr.createdBy").value("Ayesha"))
			.andExpect(jsonPath("$.qr.createdByRole").value("Branch Manager"))
			.andExpect(jsonPath("$.qr.enabled").value(true))
			.andExpect(jsonPath("$.qr.scans30Days").value(0))
			.andExpect(jsonPath("$.scanUrl", containsString("/f/")))
			.andExpect(jsonPath("$.svg", startsWith("<svg")));
	}

	@Test
	void readableIdsCountUpPerBranchPrefix() throws Exception {
		FeedbackForm form = liveForm(TENANT, "Guest feedback");
		generate(form, "Dining Area");

		send(post("/api/v1/qr-codes").contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"Lobby\",\"formId\":\"" + form.getId() + "\"}"))
			.andExpect(jsonPath("$.qr.code").value("QR-COL-0002"));
	}

	@Test
	void theBranchInTheRequestIsIgnored() throws Exception {
		FeedbackForm form = liveForm(TENANT, "Guest feedback");

		send(post("/api/v1/qr-codes").contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"Lobby\",\"formId\":\"" + form.getId() + "\",\"branchId\":\"" + KANDY
					+ "\",\"tenantId\":\"" + OTHER_TENANT + "\"}"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.qr.branchId").value(COLOMBO.toString()));
	}

	@Test
	void aTenantAdminCannotGenerateACode() throws Exception {
		FeedbackForm form = liveForm(TENANT, "Guest feedback");
		asTenantAdmin(TENANT);

		send(post("/api/v1/qr-codes").contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"Lobby\",\"formId\":\"" + form.getId() + "\"}")).andExpect(status().isForbidden());
	}

	@Test
	void aFormThatIsNotPublishedActiveAndTheirOwnIsRefused() throws Exception {
		String notPublished = draftOnlyForm(TENANT, "Draft").getId().toString();
		FeedbackForm inactive = liveForm(TENANT, "Inactive");
		inactive.changeStatus(FormStatus.INACTIVE, Instant.now());
		this.forms.saveAndFlush(inactive);
		String otherTenants = liveForm(OTHER_TENANT, "Theirs").getId().toString();

		for (String formId : List.of(notPublished, inactive.getId().toString(), otherTenants,
				UUID.randomUUID().toString())) {
			send(post("/api/v1/qr-codes").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Lobby\",\"formId\":\"" + formId + "\"}")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.formId").value("Choose a published form"));
		}
	}

	@Test
	void aNameAndAFormAreRequired() throws Exception {
		send(post("/api/v1/qr-codes").contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.name").exists())
			.andExpect(jsonPath("$.errors.formId").exists());
		send(post("/api/v1/qr-codes").contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"" + "x".repeat(121) + "\",\"formId\":\"" + UUID.randomUUID() + "\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.name").exists());
	}

	@Test
	void aBranchCannotUseTheSameNameTwiceButAnotherBranchCan() throws Exception {
		FeedbackForm form = liveForm(TENANT, "Guest feedback");
		generate(form, "Dining Area");

		send(post("/api/v1/qr-codes").contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"dining area\",\"formId\":\"" + form.getId() + "\"}"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.errors.name").exists());

		asManagerOf(KANDY, "Kandy");
		send(post("/api/v1/qr-codes").contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"Dining Area\",\"formId\":\"" + form.getId() + "\"}"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.qr.code").value("QR-KAN-0001"));
	}

	@Test
	void aManagerOfNoBranchOrAnUnavailableOrgServiceCannotGenerate() throws Exception {
		FeedbackForm form = liveForm(TENANT, "Guest feedback");
		String body = "{\"name\":\"Lobby\",\"formId\":\"" + form.getId() + "\"}";

		doThrow(ApiException.of(403, "You are not the manager of a branch", java.util.Map.of())).when(this.orgService).myBranch(any());
		send(post("/api/v1/qr-codes").contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(status().isForbidden());

		doThrow(ApiException.serviceUnavailable("The branch service is not available")).when(this.orgService).myBranch(any());
		send(post("/api/v1/qr-codes").contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(status().isServiceUnavailable());
	}

	@Test
	void anInactiveBranchCannotGenerate() throws Exception {
		FeedbackForm form = liveForm(TENANT, "Guest feedback");
		when(this.orgService.myBranch(any())).thenReturn(new MyBranch(COLOMBO.toString(), "Colombo", "Inactive"));

		send(post("/api/v1/qr-codes").contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"Lobby\",\"formId\":\"" + form.getId() + "\"}")).andExpect(status().isConflict());
	}

	// ---- listing and isolation ----

	@Test
	void aTenantAdminSeesEveryBranchOfTheirCompanyAndNothingFromAnother() throws Exception {
		FeedbackForm form = liveForm(TENANT, "Guest feedback");
		FeedbackForm theirs = liveForm(OTHER_TENANT, "Theirs");
		code(TENANT, form, COLOMBO, "Colombo", "QR-COL-0001", "Dining Area");
		code(TENANT, form, KANDY, "Kandy", "QR-KAN-0001", "Dining Area");
		code(OTHER_TENANT, theirs, UUID.randomUUID(), "Galle", "QR-GAL-0001", "Dining Area");
		asTenantAdmin(TENANT);

		send(get("/api/v1/qr-codes")).andExpect(status().isOk())
			.andExpect(jsonPath("$.items", hasSize(2)))
			.andExpect(jsonPath("$.total").value(2))
			.andExpect(jsonPath("$.counts.all").value(2))
			.andExpect(jsonPath("$.counts.enabled").value(2))
			.andExpect(jsonPath("$.counts.disabled").value(0));
	}

	@Test
	void aBranchManagerOnlySeesTheirOwnBranchEvenIfTheyAskForAnother() throws Exception {
		FeedbackForm form = liveForm(TENANT, "Guest feedback");
		code(TENANT, form, COLOMBO, "Colombo", "QR-COL-0001", "Dining Area");
		code(TENANT, form, KANDY, "Kandy", "QR-KAN-0001", "Dining Area");

		send(get("/api/v1/qr-codes")).andExpect(jsonPath("$.items", hasSize(1)))
			.andExpect(jsonPath("$.items[0].branch").value("Colombo"))
			.andExpect(jsonPath("$.counts.all").value(1));
		send(get("/api/v1/qr-codes").param("branchId", KANDY.toString())).andExpect(jsonPath("$.items", hasSize(1)))
			.andExpect(jsonPath("$.items[0].branch").value("Colombo"));
	}

	@Test
	void theListFiltersBySearchBranchFormAndStatusAndPages() throws Exception {
		FeedbackForm dine = liveForm(TENANT, "Dine-in");
		FeedbackForm delivery = liveForm(TENANT, "Delivery");
		code(TENANT, dine, COLOMBO, "Colombo", "QR-COL-0001", "Dining Area");
		QrCode off = code(TENANT, delivery, COLOMBO, "Colombo", "QR-COL-0002", "Delivery Desk");
		off.setEnabled(false, Instant.now());
		this.codes.saveAndFlush(off);
		code(TENANT, dine, KANDY, "Kandy", "QR-KAN-0001", "Takeaway");
		asTenantAdmin(TENANT);

		send(get("/api/v1/qr-codes").param("search", "delivery")).andExpect(jsonPath("$.items", hasSize(1)))
			.andExpect(jsonPath("$.items[0].code").value("QR-COL-0002"));
		send(get("/api/v1/qr-codes").param("search", "QR-KAN")).andExpect(jsonPath("$.items", hasSize(1)));
		send(get("/api/v1/qr-codes").param("branchId", COLOMBO.toString())).andExpect(jsonPath("$.items", hasSize(2)));
		send(get("/api/v1/qr-codes").param("formId", dine.getId().toString())).andExpect(jsonPath("$.items", hasSize(2)));
		send(get("/api/v1/qr-codes").param("status", "Disabled")).andExpect(jsonPath("$.items", hasSize(1)))
			.andExpect(jsonPath("$.counts.all").value(3))
			.andExpect(jsonPath("$.counts.enabled").value(2))
			.andExpect(jsonPath("$.counts.disabled").value(1));
		send(get("/api/v1/qr-codes").param("pageSize", "2")).andExpect(jsonPath("$.items", hasSize(2)))
			.andExpect(jsonPath("$.total").value(3))
			.andExpect(jsonPath("$.pageCount").value(2));
		send(get("/api/v1/qr-codes").param("pageSize", "2").param("page", "2"))
			.andExpect(jsonPath("$.items", hasSize(1)));
		send(get("/api/v1/qr-codes").param("status", "Bogus")).andExpect(status().isBadRequest());
	}

	@Test
	void aSearchWithWildcardsIsTakenLiterally() throws Exception {
		FeedbackForm form = liveForm(TENANT, "Guest feedback");
		code(TENANT, form, COLOMBO, "Colombo", "QR-COL-0001", "Dining Area");
		asTenantAdmin(TENANT);

		send(get("/api/v1/qr-codes").param("search", "%")).andExpect(jsonPath("$.items", hasSize(0)));
		send(get("/api/v1/qr-codes").param("search", "_")).andExpect(jsonPath("$.items", hasSize(0)));
	}

	@Test
	void theFiltersListOnlyWhatTheCallerCanSee() throws Exception {
		FeedbackForm form = liveForm(TENANT, "Guest feedback");
		FeedbackForm theirs = liveForm(OTHER_TENANT, "Theirs");
		code(TENANT, form, COLOMBO, "Colombo", "QR-COL-0001", "Dining Area");
		code(TENANT, form, KANDY, "Kandy", "QR-KAN-0001", "Dining Area");
		code(OTHER_TENANT, theirs, UUID.randomUUID(), "Galle", "QR-GAL-0001", "Dining Area");

		send(get("/api/v1/qr-codes/filters")).andExpect(jsonPath("$.branches", hasSize(1)))
			.andExpect(jsonPath("$.branches[0].name").value("Colombo"))
			.andExpect(jsonPath("$.forms", hasSize(1)));
		asTenantAdmin(TENANT);
		send(get("/api/v1/qr-codes/filters")).andExpect(jsonPath("$.branches", hasSize(2)))
			.andExpect(jsonPath("$.forms[0].name").value("Guest feedback"));
	}

	@Test
	void theFormOptionsAreThePublishedActiveFormsOfTheCompany() throws Exception {
		liveForm(TENANT, "Guest feedback");
		draftOnlyForm(TENANT, "Draft");
		FeedbackForm inactive = liveForm(TENANT, "Inactive");
		inactive.changeStatus(FormStatus.INACTIVE, Instant.now());
		this.forms.saveAndFlush(inactive);
		liveForm(OTHER_TENANT, "Theirs");

		send(get("/api/v1/qr-codes/form-options")).andExpect(status().isOk())
			.andExpect(jsonPath("$.items", hasSize(1)))
			.andExpect(jsonPath("$.items[0].name").value("Guest feedback"))
			.andExpect(jsonPath("$.items[0].version").value("v1"));
	}

	// ---- opening one, enabling and disabling ----

	@Test
	void anotherCompanysCodeIsNotFound() throws Exception {
		FeedbackForm theirs = liveForm(OTHER_TENANT, "Theirs");
		QrCode foreign = code(OTHER_TENANT, theirs, COLOMBO, "Colombo", "QR-COL-0001", "Dining Area");
		asTenantAdmin(TENANT);

		send(get("/api/v1/qr-codes/" + foreign.getId())).andExpect(status().isNotFound());
		send(put("/api/v1/qr-codes/" + foreign.getId() + "/status").contentType(MediaType.APPLICATION_JSON)
			.content("{\"enabled\":false}")).andExpect(status().isNotFound());
		send(get("/api/v1/qr-codes/" + foreign.getId() + "/image")).andExpect(status().isNotFound());
		send(get("/api/v1/qr-codes/not-an-id")).andExpect(status().isNotFound());
	}

	@Test
	void aBranchManagerCannotOpenOrChangeAnotherBranchsCode() throws Exception {
		FeedbackForm form = liveForm(TENANT, "Guest feedback");
		QrCode kandy = code(TENANT, form, KANDY, "Kandy", "QR-KAN-0001", "Dining Area");

		send(get("/api/v1/qr-codes/" + kandy.getId())).andExpect(status().isNotFound());
		send(put("/api/v1/qr-codes/" + kandy.getId() + "/status").contentType(MediaType.APPLICATION_JSON)
			.content("{\"enabled\":false}")).andExpect(status().isNotFound());
		send(get("/api/v1/qr-codes/" + kandy.getId() + "/image")).andExpect(status().isNotFound());
	}

	@Test
	void aTenantAdminDisablesAndEnablesACodeWithoutDeletingIt() throws Exception {
		FeedbackForm form = liveForm(TENANT, "Guest feedback");
		QrCode qr = code(TENANT, form, COLOMBO, "Colombo", "QR-COL-0001", "Dining Area");
		asTenantAdmin(TENANT);

		send(put("/api/v1/qr-codes/" + qr.getId() + "/status").contentType(MediaType.APPLICATION_JSON)
			.content("{\"enabled\":false}")).andExpect(status().isOk()).andExpect(jsonPath("$.qr.enabled").value(false));
		send(get("/api/v1/qr-codes").param("status", "Disabled")).andExpect(jsonPath("$.items", hasSize(1)));
		send(put("/api/v1/qr-codes/" + qr.getId() + "/status").contentType(MediaType.APPLICATION_JSON)
			.content("{\"enabled\":true}")).andExpect(jsonPath("$.qr.enabled").value(true));
		send(put("/api/v1/qr-codes/" + qr.getId() + "/status").contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isBadRequest());
	}

	@Test
	void aBranchManagerCanDisableTheirOwnBranchsCode() throws Exception {
		FeedbackForm form = liveForm(TENANT, "Guest feedback");
		QrCode qr = code(TENANT, form, COLOMBO, "Colombo", "QR-COL-0001", "Dining Area");

		send(put("/api/v1/qr-codes/" + qr.getId() + "/status").contentType(MediaType.APPLICATION_JSON)
			.content("{\"enabled\":false}")).andExpect(jsonPath("$.qr.enabled").value(false));
	}

	// ---- the picture ----

	@Test
	void theImageIsAPngOrAnSvg() throws Exception {
		FeedbackForm form = liveForm(TENANT, "Guest feedback");
		String id = generate(form, "Dining Area");

		byte[] png = send(get("/api/v1/qr-codes/" + id + "/image")).andExpect(status().isOk())
			.andExpect(content().contentType(MediaType.IMAGE_PNG))
			.andExpect(header().string("Content-Disposition", containsString("QR-COL-0001.png")))
			.andReturn()
			.getResponse()
			.getContentAsByteArray();
		assertArrayEquals(new byte[] { (byte) 0x89, 'P', 'N', 'G' }, java.util.Arrays.copyOf(png, 4));

		send(get("/api/v1/qr-codes/" + id + "/image").param("format", "svg")).andExpect(status().isOk())
			.andExpect(content().contentType("image/svg+xml"))
			.andExpect(content().string(startsWith("<svg")));
		send(get("/api/v1/qr-codes/" + id + "/image").param("format", "gif")).andExpect(status().isBadRequest());
	}

	// ---- customers opening a code ----

	@Test
	void aCustomerOpensAnEnabledCodeWithoutSigningInAndTheScanIsCounted() throws Exception {
		FeedbackForm form = liveForm(TENANT, "Guest feedback");
		String id = generate(form, "Dining Area");
		QrCode saved = this.codes.findAll().stream().filter((c) -> c.getId().toString().equals(id)).findFirst().orElseThrow();

		this.mockMvc.perform(get("/public/v1/qr/" + saved.getPublicCode()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.branch").value("Colombo"))
			.andExpect(jsonPath("$.formId").value(form.getId().toString()))
			.andExpect(jsonPath("$.name").value("Guest feedback"))
			.andExpect(jsonPath("$.questions", hasSize(1)))
			// Nothing about the company or who generated the code reaches a customer.
			.andExpect(jsonPath("$.tenantId").doesNotExist())
			.andExpect(jsonPath("$.createdBy").doesNotExist());
		this.mockMvc.perform(get("/public/v1/qr/" + saved.getPublicCode())).andExpect(status().isOk());

		send(get("/api/v1/qr-codes/" + id)).andExpect(jsonPath("$.qr.scans30Days").value(2));
	}

	@Test
	void aDisabledUnknownOrUnavailableCodeAllAnswerTheSame404() throws Exception {
		FeedbackForm form = liveForm(TENANT, "Guest feedback");
		QrCode disabled = code(TENANT, form, COLOMBO, "Colombo", "QR-COL-0001", "Dining Area");
		disabled.setEnabled(false, Instant.now());
		this.codes.saveAndFlush(disabled);

		FeedbackForm inactiveForm = liveForm(TENANT, "Inactive");
		QrCode onInactive = code(TENANT, inactiveForm, COLOMBO, "Colombo", "QR-COL-0002", "Lobby");
		inactiveForm.changeStatus(FormStatus.INACTIVE, Instant.now());
		this.forms.saveAndFlush(inactiveForm);

		for (String code : List.of(disabled.getPublicCode(), onInactive.getPublicCode(), "no-such-code")) {
			this.mockMvc.perform(get("/public/v1/qr/" + code))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("This QR code is not available"));
		}
	}

	// ---- who may call ----

	@Test
	void staffAndAnonymousCallersAreRefused() throws Exception {
		asStaff();
		send(get("/api/v1/qr-codes")).andExpect(status().isForbidden());
		this.mockMvc.perform(get("/api/v1/qr-codes")).andExpect(status().isUnauthorized());
	}

	@Test
	void aBranchManagerStillCannotUseTheFormsApi() throws Exception {
		send(get("/api/v1/forms")).andExpect(status().isForbidden());
	}

	// ---- the database itself keeps companies apart ----

	@Test
	void theDatabaseRefusesACodeThatPointsAtAnotherCompanysForm() {
		FeedbackForm theirs = liveForm(OTHER_TENANT, "Theirs");

		assertThrows(DataIntegrityViolationException.class,
				() -> code(TENANT, theirs, COLOMBO, "Colombo", "QR-COL-0001", "Dining Area"));
	}

}
