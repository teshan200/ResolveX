package com.resolvex.feedback.form;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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

/** Autosave and publish through the whole request path, against the real database. Each test rolls back. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class FormPublishingTests {

	private static final UUID TENANT = UUID.randomUUID();

	private static final UUID OTHER_TENANT = UUID.randomUUID();

	private static final String READY = """
			{"name":"Guest feedback · Dine-in","questions":[
			  {"id":"q1","type":"rating","text":"How was your visit today?","required":true,"options":[]},
			  {"id":"q2","type":"choice","text":"How did you dine?","required":true,
			   "options":["Dine in","Takeaway","Delivery"]},
			  {"id":"feedback","type":"feedback","text":"Your feedback","required":true,"options":[]}
			]}
			""";

	private static final String CHANGED = """
			{"name":"Guest feedback · Dine-in (new)","questions":[
			  {"id":"q1","type":"rating","text":"How was your visit today?","required":true,"options":[]},
			  {"id":"q3","type":"tiles","text":"Which area was the problem?","required":true,
			   "options":["Food","Service","Cleanliness"]},
			  {"id":"feedback","type":"feedback","text":"Your feedback","required":true,"options":[]}
			]}
			""";

	@Autowired
	private MockMvc mockMvc;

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

	private String newForm() throws Exception {
		String response = send(post("/api/v1/forms")).andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return JsonPath.read(response, "$.id");
	}

	private ResultActions autosave(String id, String body) throws Exception {
		return send(put("/api/v1/forms/" + id + "/draft").contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private ResultActions publish(String id) throws Exception {
		return send(post("/api/v1/forms/" + id + "/publish"));
	}

	// ---- version history ----

	@Test
	void historyListsEveryVersionNewestFirst() throws Exception {
		String id = newForm();
		autosave(id, READY);
		publish(id).andExpect(status().isOk());
		autosave(id, CHANGED);
		publish(id).andExpect(status().isOk());
		autosave(id, READY);

		send(get("/api/v1/forms/" + id + "/versions")).andExpect(status().isOk())
			.andExpect(jsonPath("$[*].number", contains(3, 2, 1)))
			.andExpect(jsonPath("$[*].state", contains("Draft", "Published", "Retired")))
			.andExpect(jsonPath("$[2].questions[*].id", contains("q1", "q2", "feedback")));
	}

	@Test
	void anotherCompanyCannotReadTheHistory() throws Exception {
		String id = newForm();
		asTenantAdmin(OTHER_TENANT);
		send(get("/api/v1/forms/" + id + "/versions")).andExpect(status().isNotFound());
	}

	// ---- autosave ----

	@Test
	void autosaveReplacesTheDraftsNameAndQuestions() throws Exception {
		String id = newForm();
		autosave(id, READY)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("Draft"))
			.andExpect(jsonPath("$.draft.number").value(1))
			.andExpect(jsonPath("$.draft.name").value("Guest feedback · Dine-in"))
			.andExpect(jsonPath("$.draft.questions[*].id", contains("q1", "q2", "feedback")))
			.andExpect(jsonPath("$.draft.questions[1].options", contains("Dine in", "Takeaway", "Delivery")));
		autosave(id, CHANGED).andExpect(jsonPath("$.draft.number").value(1))
			.andExpect(jsonPath("$.draft.questions[*].id", contains("q1", "q3", "feedback")));
		send(get("/api/v1/forms/" + id)).andExpect(jsonPath("$.draft.name").value("Guest feedback · Dine-in (new)"));
	}

	@Test
	void aFieldThatNoLongerExistsIsIgnored() throws Exception {
		String id = newForm();
		autosave(id, """
				{"name":"Old client","questions":[{"id":"q1","type":"rating","text":"How was it?","aiHint":true},
				  {"id":"feedback","type":"feedback","text":"Your feedback","required":true,"options":[]}
				]}
				""").andExpect(status().isOk()).andExpect(jsonPath("$.draft.questions[0].aiHint").doesNotExist());
	}

	@Test
	void autosaveKeepsUnfinishedQuestions() throws Exception {
		String id = newForm();
		autosave(id, """
				{"name":"Banquet & events","questions":[{"id":"q1","type":"dropdown","text":"","options":[]},
				  {"id":"feedback","type":"feedback","text":"Your feedback","required":true,"options":[]}
				]}
				""").andExpect(status().isOk()).andExpect(jsonPath("$.draft.questions", hasSize(2)));
	}

	@Test
	void anInvalidAutosaveIsRefusedAndTheDraftStaysAsItWas() throws Exception {
		String id = newForm();
		autosave(id, READY).andExpect(status().isOk());
		autosave(id, """
				{"name":"Form","questions":[{"id":"q1","type":"rating","text":"x","options":["1"]},
				  {"id":"feedback","type":"feedback","text":"Your feedback","required":true,"options":[]}
				]}
				""")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors['questions[0].options']").value("This question type has no options"));
		send(get("/api/v1/forms/" + id)).andExpect(jsonPath("$.draft.questions[*].id", contains("q1", "q2", "feedback")));
	}

	@Test
	void autosaveNeedsANameAndTheQuestions() throws Exception {
		String id = newForm();
		send(put("/api/v1/forms/" + id + "/draft"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.name").value("Enter a form name"))
			.andExpect(jsonPath("$.errors.questions").value("Questions are required"));
	}

	// ---- publish ----

	@Test
	void publishingMakesTheDraftLive() throws Exception {
		String id = newForm();
		autosave(id, READY);
		publish(id)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("Published"))
			.andExpect(jsonPath("$.draft").value(nullValue()))
			.andExpect(jsonPath("$.live.number").value(1))
			.andExpect(jsonPath("$.live.state").value("Published"))
			.andExpect(jsonPath("$.live.publishedAt").exists())
			.andExpect(jsonPath("$.live.questions[*].id", contains("q1", "q2", "feedback")));
		send(get("/api/v1/forms"))
			.andExpect(jsonPath("$.items[*].version", contains("v1")))
			.andExpect(jsonPath("$.items[*].status", contains("Published")));
	}

	@Test
	void editingALiveFormOpensTheNextDraftAndLeavesTheLiveVersionAlone() throws Exception {
		String id = newForm();
		autosave(id, READY);
		publish(id);

		autosave(id, CHANGED)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("Published"))
			.andExpect(jsonPath("$.draft.number").value(2))
			.andExpect(jsonPath("$.draft.questions[*].id", contains("q1", "q3", "feedback")))
			.andExpect(jsonPath("$.live.number").value(1))
			.andExpect(jsonPath("$.live.questions[*].id", contains("q1", "q2", "feedback")));
		// A second autosave keeps working on v2; it does not open v3.
		autosave(id, READY).andExpect(jsonPath("$.draft.number").value(2));
		send(get("/api/v1/forms"))
			.andExpect(jsonPath("$.items[*].version", contains("v2 draft", "v1")))
			.andExpect(jsonPath("$.counts.published").value(1))
			.andExpect(jsonPath("$.counts.draft").value(1));
	}

	@Test
	void publishingANewVersionRetiresThePreviousOne() throws Exception {
		String id = newForm();
		autosave(id, READY);
		publish(id);
		autosave(id, CHANGED);

		publish(id)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.live.number").value(2))
			.andExpect(jsonPath("$.live.name").value("Guest feedback · Dine-in (new)"))
			.andExpect(jsonPath("$.draft").value(nullValue()));

		List<FormVersion> all = this.versions.findByFormIdOrderByNumberDesc(UUID.fromString(id));
		assertEquals(List.of(VersionState.PUBLISHED, VersionState.RETIRED), all.stream().map(FormVersion::getState).toList());
		// The retired version keeps exactly the questions customers answered.
		assertEquals(List.of("q1", "q2", "feedback"), all.get(1).getQuestions().stream().map(FormQuestion::id).toList());
		send(get("/api/v1/forms")).andExpect(jsonPath("$.items[*].version", contains("v2")));
	}

	@Test
	void anUnfinishedFormCannotBePublished() throws Exception {
		String id = newForm();
		autosave(id, """
				{"name":"Guest feedback","questions":[
				  {"id":"q1","type":"rating","text":"How was it?","options":[]},
				  {"id":"q2","type":"dropdown","text":"Which staff member served you?","options":[]},
				  {"id":"feedback","type":"feedback","text":"Your feedback","required":true,"options":[]}
				]}
				""");
		publish(id)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").value("This form is not ready to publish"))
			.andExpect(jsonPath("$.errors['questions[1].options']").value("Add at least 2 options"));
		send(get("/api/v1/forms/" + id))
			.andExpect(jsonPath("$.status").value("Draft"))
			.andExpect(jsonPath("$.live").value(nullValue()));
	}

	@Test
	void aNewFormCanBePublishedWithOnlyTheFeedbackQuestion() throws Exception {
		publish(newForm()).andExpect(status().isOk()).andExpect(jsonPath("$.live.questions[0].type").value("feedback"));
	}

	@Test
	void theFeedbackQuestionCannotBeRemoved() throws Exception {
		String id = newForm();
		autosave(id, """
				{"name":"Form","questions":[{"id":"q1","type":"rating","text":"How was it?"}]}
				""").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.questions").value("Every form needs one required feedback question"));
		send(get("/api/v1/forms/" + id)).andExpect(jsonPath("$.draft.questions[0].type").value("feedback"));
	}

	@Test
	void publishingWithoutChangesIsAConflict() throws Exception {
		String id = newForm();
		autosave(id, READY);
		publish(id);
		publish(id)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.status").value(409))
			.andExpect(jsonPath("$.message").value("There are no unpublished changes to publish."));
	}

	// ---- other companies ----

	@Test
	void anotherCompanyCannotSaveOrPublishTheForm() throws Exception {
		String id = newForm();
		autosave(id, READY);
		asTenantAdmin(OTHER_TENANT);
		autosave(id, CHANGED).andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value("Form not found"));
		publish(id).andExpect(status().isNotFound());

		asTenantAdmin(TENANT);
		send(get("/api/v1/forms/" + id))
			.andExpect(jsonPath("$.status").value("Draft"))
			.andExpect(jsonPath("$.draft.name").value("Guest feedback · Dine-in"));
	}

	@Test
	void unknownFormsAreNotFound() throws Exception {
		autosave(UUID.randomUUID().toString(), READY).andExpect(status().isNotFound());
		publish("not-a-uuid").andExpect(status().isNotFound());
	}

}
