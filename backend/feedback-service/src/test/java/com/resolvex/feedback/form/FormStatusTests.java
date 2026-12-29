package com.resolvex.feedback.form;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;
import com.resolvex.feedback.identity.Caller;
import com.resolvex.feedback.identity.TenantServiceClient;

/** Activate/deactivate and the customer's public read, against the real database. Each test rolls back. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class FormStatusTests {

	private static final UUID TENANT = UUID.randomUUID();

	private static final UUID OTHER_TENANT = UUID.randomUUID();

	private static final String V1 = """
			{"name":"Guest feedback · Dine-in","questions":[
			  {"id":"q1","type":"rating","text":"How was your visit today?","required":true,"options":[]},
			  {"id":"q2","type":"choice","text":"How did you dine?","required":true,
			   "options":["Dine in","Takeaway","Delivery"]},
			  {"id":"feedback","type":"feedback","text":"Your feedback","required":true,"options":[]}
			]}
			""";

	private static final String V2 = """
			{"name":"Guest feedback · Dine-in (new)","questions":[
			  {"id":"q1","type":"rating","text":"How was your visit today?","required":true,"options":[]},
			  {"id":"feedback","type":"feedback","text":"Your feedback","required":true,"options":[]}
			]}
			""";

	@Autowired
	private MockMvc mockMvc;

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

	/** A customer: no token at all. */
	private ResultActions openAsCustomer(String id) throws Exception {
		return this.mockMvc.perform(get("/public/v1/forms/" + id));
	}

	private String newForm() throws Exception {
		String response = send(post("/api/v1/forms")).andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return JsonPath.read(response, "$.id");
	}

	private void autosave(String id, String body) throws Exception {
		send(put("/api/v1/forms/" + id + "/draft").contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(status().isOk());
	}

	private void publish(String id) throws Exception {
		send(post("/api/v1/forms/" + id + "/publish")).andExpect(status().isOk());
	}

	private String publishedForm() throws Exception {
		String id = newForm();
		autosave(id, V1);
		publish(id);
		return id;
	}

	private ResultActions setActive(String id, String body) throws Exception {
		return send(put("/api/v1/forms/" + id + "/status").contentType(MediaType.APPLICATION_JSON).content(body));
	}

	// ---- activate / deactivate ----

	@Test
	void deactivatingAPublishedFormMakesItInactiveAndKeepsItsVersions() throws Exception {
		String id = publishedForm();
		setActive(id, "{\"active\":false}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("Inactive"))
			.andExpect(jsonPath("$.active").value(false))
			.andExpect(jsonPath("$.live.number").value(1));

		send(get("/api/v1/forms")).andExpect(jsonPath("$.items", hasSize(1)))
			.andExpect(jsonPath("$.items[0].status").value("Inactive"))
			.andExpect(jsonPath("$.items[0].version").value("v1"))
			.andExpect(jsonPath("$.counts.inactive").value(1))
			.andExpect(jsonPath("$.counts.published").value(0));
	}

	@Test
	void activatingAgainBringsBackThePublishedForm() throws Exception {
		String id = publishedForm();
		setActive(id, "{\"active\":false}").andExpect(status().isOk());
		setActive(id, "{\"active\":true}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("Published"))
			.andExpect(jsonPath("$.active").value(true));
	}

	@Test
	void aNeverPublishedFormCanBeDeactivatedAndActivatedAsADraft() throws Exception {
		String id = newForm();
		setActive(id, "{\"active\":false}").andExpect(jsonPath("$.status").value("Inactive"));
		setActive(id, "{\"active\":true}").andExpect(jsonPath("$.status").value("Draft"));
	}

	@Test
	void settingTheSameStatusAgainIsHarmless() throws Exception {
		String id = publishedForm();
		setActive(id, "{\"active\":true}").andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("Published"));
	}

	@Test
	void theStatusMustBeGiven() throws Exception {
		String id = publishedForm();
		setActive(id, "{}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.active").value("Choose active or inactive"));
		send(put("/api/v1/forms/" + id + "/status")).andExpect(status().isBadRequest());
	}

	@Test
	void anotherCompanysFormCannotBeDeactivated() throws Exception {
		String id = publishedForm();
		asTenantAdmin(OTHER_TENANT);
		setActive(id, "{\"active\":false}").andExpect(status().isNotFound());
		asTenantAdmin(TENANT);
		send(get("/api/v1/forms/" + id)).andExpect(jsonPath("$.status").value("Published"));
	}

	// ---- public read ----

	@Test
	void aCustomerReadsTheLiveVersionWithoutSigningIn() throws Exception {
		String id = publishedForm();
		openAsCustomer(id).andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(id))
			.andExpect(jsonPath("$.version").value(1))
			.andExpect(jsonPath("$.versionId").isString())
			.andExpect(jsonPath("$.name").value("Guest feedback · Dine-in"))
			.andExpect(jsonPath("$.questions[*].id", contains("q1", "q2", "feedback")))
			.andExpect(jsonPath("$.tenantId").doesNotExist())
			.andExpect(jsonPath("$.draft").doesNotExist());
	}

	@Test
	void unpublishedChangesStayHiddenUntilTheyArePublished() throws Exception {
		String id = publishedForm();
		autosave(id, V2);
		openAsCustomer(id).andExpect(jsonPath("$.version").value(1))
			.andExpect(jsonPath("$.questions", hasSize(3)));

		publish(id);
		openAsCustomer(id).andExpect(jsonPath("$.version").value(2))
			.andExpect(jsonPath("$.name").value("Guest feedback · Dine-in (new)"))
			.andExpect(jsonPath("$.questions", hasSize(2)));
	}

	@Test
	void aFormThatWasNeverPublishedIsNotAvailable() throws Exception {
		String id = newForm();
		autosave(id, V1);
		openAsCustomer(id).andExpect(status().isNotFound())
			.andExpect(jsonPath("$.message").value("This form is not available"));
	}

	@Test
	void anInactiveFormIsNotAvailableUntilItIsActivatedAgain() throws Exception {
		String id = publishedForm();
		setActive(id, "{\"active\":false}").andExpect(status().isOk());
		openAsCustomer(id).andExpect(status().isNotFound())
			.andExpect(jsonPath("$.message").value("This form is not available"));

		setActive(id, "{\"active\":true}").andExpect(status().isOk());
		openAsCustomer(id).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
	}

	@Test
	void unknownAndMalformedIdsAreNotAvailable() throws Exception {
		openAsCustomer(UUID.randomUUID().toString()).andExpect(status().isNotFound())
			.andExpect(jsonPath("$.message").value("This form is not available"));
		openAsCustomer("not-a-form").andExpect(status().isNotFound());
	}

	@Test
	void customersCanOnlyRead() throws Exception {
		String id = publishedForm();
		this.mockMvc.perform(post("/public/v1/forms/" + id)).andExpect(status().isUnauthorized());
	}

}
