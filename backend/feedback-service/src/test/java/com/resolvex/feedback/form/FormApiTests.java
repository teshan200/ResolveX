package com.resolvex.feedback.form;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;
import com.resolvex.feedback.identity.Caller;
import com.resolvex.feedback.identity.TenantServiceClient;

/**
 * List, create and open forms through the whole request path with the real security setup and the real database.
 * Only the token check and the call to tenant-service are replaced. Each test rolls back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class FormApiTests {

	private static final UUID TENANT = UUID.randomUUID();

	private static final UUID OTHER_TENANT = UUID.randomUUID();

	private static final List<FormQuestion> QUESTIONS = List.of(
			new FormQuestion("q1", "rating", "How was your visit today?", true, List.of()),
			new FormQuestion("q2", "choice", "How did you dine?", true, List.of("Dine in", "Takeaway")));

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private FeedbackFormRepository forms;

	@Autowired
	private FormVersionRepository versions;

	@MockitoBean
	private JwtDecoder jwtDecoder;

	@MockitoBean
	private TenantServiceClient tenantService;

	@BeforeEach
	void aVerifiedTenantAdmin() {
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

	private ResultActions send(MockHttpServletRequestBuilder request) throws Exception {
		return this.mockMvc.perform(request.header("Authorization", "Bearer token"));
	}

	private String create(String body) throws Exception {
		String response = send(post("/api/v1/forms").contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return JsonPath.read(response, "$.id");
	}

	// ---- fixtures written straight to the database (publishing has no endpoint until the next step) ----

	private FeedbackForm form(UUID tenant, Instant at) {
		return this.forms.saveAndFlush(new FeedbackForm(UUID.randomUUID(), tenant, at));
	}

	private FormVersion version(FeedbackForm form, int number, String name, Instant at) {
		return this.versions.saveAndFlush(FormVersion.draft(form.getId(), form.getTenantId(), number, name, QUESTIONS, at));
	}

	private FormVersion published(FeedbackForm form, int number, String name, Instant at) {
		FormVersion version = version(form, number, name, at);
		version.publish(at);
		return this.versions.saveAndFlush(version);
	}

	/**
	 * The Figma list in small: "Dine-in" live as v1 with a v2 draft, "Banquet" only ever a draft, and "Breakfast"
	 * inactive after v2 replaced v1. Plus one form of another company that must never show.
	 */
	private void figmaLikeForms() {
		Instant now = Instant.now();
		FeedbackForm dineIn = form(TENANT, now.minusSeconds(500));
		published(dineIn, 1, "Guest feedback · Dine-in", now.minusSeconds(400));
		version(dineIn, 2, "Guest feedback · Dine-in", now.minusSeconds(10));

		FeedbackForm banquet = form(TENANT, now.minusSeconds(300));
		version(banquet, 1, "Banquet & events", now.minusSeconds(200));

		FeedbackForm breakfast = form(TENANT, now.minusSeconds(900));
		FormVersion old = published(breakfast, 1, "Breakfast buffet", now.minusSeconds(900));
		old.retire(now.minusSeconds(800));
		this.versions.saveAndFlush(old);
		published(breakfast, 2, "Breakfast buffet (2025)", now.minusSeconds(800));
		breakfast.changeStatus(FormStatus.INACTIVE, now.minusSeconds(700));
		this.forms.saveAndFlush(breakfast);

		FeedbackForm foreign = form(OTHER_TENANT, now);
		version(foreign, 1, "Someone else's form", now);
	}

	// ---- create ----

	@Test
	void aNewFormStartsAsUntitledDraftV1() throws Exception {
		send(post("/api/v1/forms"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.status").value("Draft"))
			.andExpect(jsonPath("$.active").value(true))
			.andExpect(jsonPath("$.draft.number").value(1))
			.andExpect(jsonPath("$.draft.state").value("Draft"))
			.andExpect(jsonPath("$.draft.name").value("Untitled form"))
			.andExpect(jsonPath("$.draft.questions", hasSize(1)))
			.andExpect(jsonPath("$.draft.questions[0].type").value("feedback"))
			.andExpect(jsonPath("$.draft.questions[0].required").value(true))
			.andExpect(jsonPath("$.live").value(nullValue()));
	}

	@Test
	void aNewFormKeepsTheGivenNameAndQuestions() throws Exception {
		String id = create("""
				{"name":"  Takeaway counter ","questions":[
				  {"id":"q1","type":"rating","text":"How was it?","required":true,"options":[]},
				  {"id":"q2","type":"tiles","text":"What went wrong?","required":false,"options":["Food","Wait"]},
				  {"id":"feedback","type":"feedback","text":"Your feedback","required":true,"options":[]}
				]}
				""");
		send(get("/api/v1/forms/" + id))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(id))
			.andExpect(jsonPath("$.draft.name").value("Takeaway counter"))
			.andExpect(jsonPath("$.draft.questions[1].type").value("tiles"))
			.andExpect(jsonPath("$.draft.questions[1].options", contains("Food", "Wait")))
			.andExpect(jsonPath("$.draft.questions[1].required").value(false));
	}

	@Test
	void anInvalidNewFormIsRefusedWithFieldErrors() throws Exception {
		send(post("/api/v1/forms").contentType(MediaType.APPLICATION_JSON).content("""
				{"name":"Form","questions":[{"id":"q1","type":"slider","text":"x","options":[]},
				  {"id":"feedback","type":"feedback","text":"Your feedback","required":true,"options":[]}
				]}
				"""))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.status").value(400))
			.andExpect(jsonPath("$.errors['questions[0].type']").value("Unknown question type"));
		send(post("/api/v1/forms").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\" \"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.name").value("Enter a form name"));
	}

	@Test
	void aBranchManagerCannotCreateForms() throws Exception {
		when(this.tenantService.whoIs(any(), any()))
			.thenReturn(new Caller("m-sub", "m@spicegarden.lk", "Manager", TENANT, "BRANCH_MANAGER", true));
		send(post("/api/v1/forms")).andExpect(status().isForbidden());
	}

	// ---- open ----

	@Test
	void openingAPublishedFormWithADraftReturnsBoth() throws Exception {
		Instant now = Instant.now();
		FeedbackForm form = form(TENANT, now);
		published(form, 1, "Live name", now.minusSeconds(60));
		version(form, 2, "Draft name", now);

		send(get("/api/v1/forms/" + form.getId()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("Published"))
			.andExpect(jsonPath("$.live.number").value(1))
			.andExpect(jsonPath("$.live.name").value("Live name"))
			.andExpect(jsonPath("$.live.publishedAt").exists())
			.andExpect(jsonPath("$.draft.number").value(2))
			.andExpect(jsonPath("$.draft.name").value("Draft name"));
	}

	@Test
	void anotherCompanysFormIsNotFound() throws Exception {
		String id = create("{}");
		asTenantAdmin(OTHER_TENANT);
		send(get("/api/v1/forms/" + id))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.status").value(404))
			.andExpect(jsonPath("$.message").value("Form not found"));
	}

	@Test
	void unknownOrMalformedIdsAreNotFound() throws Exception {
		send(get("/api/v1/forms/" + UUID.randomUUID())).andExpect(status().isNotFound());
		send(get("/api/v1/forms/not-a-uuid")).andExpect(status().isNotFound());
	}

	// ---- list ----

	@Test
	void anEmptyCompanyHasNoForms() throws Exception {
		send(get("/api/v1/forms"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items", hasSize(0)))
			.andExpect(jsonPath("$.total").value(0))
			.andExpect(jsonPath("$.counts.all").value(0));
	}

	@Test
	void theListShowsALiveVersionAndItsDraftAsTwoRows() throws Exception {
		figmaLikeForms();
		send(get("/api/v1/forms"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.total").value(4))
			.andExpect(jsonPath("$.counts.all").value(4))
			.andExpect(jsonPath("$.counts.published").value(1))
			.andExpect(jsonPath("$.counts.draft").value(2))
			.andExpect(jsonPath("$.counts.inactive").value(1))
			// Newest first: the v2 draft, Banquet, the live v1, then the inactive Breakfast form.
			.andExpect(jsonPath("$.items[*].version", contains("v2 draft", "v1", "v1", "v2")))
			.andExpect(jsonPath("$.items[*].status", contains("Draft", "Draft", "Published", "Inactive")))
			.andExpect(jsonPath("$.items[*].name",
					contains("Guest feedback · Dine-in", "Banquet & events", "Guest feedback · Dine-in",
							"Breakfast buffet (2025)")))
			.andExpect(jsonPath("$.items[0].formId").value(JsonPath.<String>read(
					send(get("/api/v1/forms")).andReturn().getResponse().getContentAsString(), "$.items[2].formId")))
			.andExpect(jsonPath("$.items[0].responses").value(nullValue()))
			.andExpect(jsonPath("$.items[0].completion").value(nullValue()))
			.andExpect(jsonPath("$.items[0].scope").value(nullValue()));
	}

	@Test
	void theChipsFilterByStatusButTheCountsStayTheSame() throws Exception {
		figmaLikeForms();
		send(get("/api/v1/forms").param("status", "Draft"))
			.andExpect(jsonPath("$.items", hasSize(2)))
			.andExpect(jsonPath("$.items[*].status", contains("Draft", "Draft")))
			.andExpect(jsonPath("$.counts.all").value(4));
		send(get("/api/v1/forms").param("status", "Inactive"))
			.andExpect(jsonPath("$.items[*].name", contains("Breakfast buffet (2025)")));
	}

	@Test
	void searchMatchesTheNameWhateverTheCase() throws Exception {
		figmaLikeForms();
		send(get("/api/v1/forms").param("search", "  DINE-in "))
			.andExpect(jsonPath("$.items", hasSize(2)))
			.andExpect(jsonPath("$.total").value(2))
			.andExpect(jsonPath("$.counts.all").value(4));
		send(get("/api/v1/forms").param("search", "someone")).andExpect(jsonPath("$.items", hasSize(0)));
	}

	@Test
	void theListCanBeSortedByNameAndStatus() throws Exception {
		figmaLikeForms();
		send(get("/api/v1/forms").param("sort", "name"))
			.andExpect(jsonPath("$.items[*].name", contains("Banquet & events", "Breakfast buffet (2025)",
					"Guest feedback · Dine-in", "Guest feedback · Dine-in")));
		send(get("/api/v1/forms").param("sort", "status").param("direction", "desc"))
			.andExpect(jsonPath("$.items[*].status", contains("Published", "Draft", "Draft", "Inactive")));
		send(get("/api/v1/forms").param("sort", "updated"))
			.andExpect(jsonPath("$.items[*].version", contains("v2", "v1", "v1", "v2 draft")));
	}

	@Test
	void unknownFiltersAreRefused() throws Exception {
		send(get("/api/v1/forms").param("status", "Archived"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.status").exists());
		send(get("/api/v1/forms").param("sort", "colour"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.sort").exists());
	}

	@Test
	void aNewFormAppearsFirstInTheList() throws Exception {
		figmaLikeForms();
		String id = create("{\"name\":\"Delivery experience\"}");
		send(get("/api/v1/forms"))
			.andExpect(jsonPath("$.items[0].formId").value(id))
			.andExpect(jsonPath("$.items[0].version").value("v1"))
			.andExpect(jsonPath("$.items[0].status").value("Draft"));
	}

}
