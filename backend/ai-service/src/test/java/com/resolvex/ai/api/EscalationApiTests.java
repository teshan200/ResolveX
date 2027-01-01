package com.resolvex.ai.api;

import com.resolvex.ai.triage.FakeTriageEngine;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TriageApiTests.Fake.class)
class EscalationApiTests {

	private static final String KEY = "test-internal-key";

	private static final String BODY = """
			{"text": "The table was dirty", "fromDesignation": "Cleaner", "fromLevel": 1, "levels": [
			  {"level": 1, "designations": ["Cleaner"]},
			  {"level": 2, "designations": ["Head Waiter", "Cleaning Supervisor"]},
			  {"level": 3, "designations": ["Branch Manager"]}]}""";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private FakeTriageEngine engine;

	private ResultActions send(String key, String body) throws Exception {
		var request = post("/internal/v1/escalation").contentType(MediaType.APPLICATION_JSON).content(body);
		if (key != null) {
			request.header("X-Internal-Key", key);
		}
		return this.mvc.perform(request);
	}

	@Test
	void refusesACallerWithoutTheKey() throws Exception {
		send(null, BODY).andExpect(status().isUnauthorized());
		send("wrong-key", BODY).andExpect(status().isUnauthorized());
	}

	@Test
	void returnsTheNextRole() throws Exception {
		this.engine.willChooseNext("Cleaning Supervisor", 0.8);

		send(KEY, BODY).andExpect(status().isOk())
			.andExpect(jsonPath("$.designation").value("Cleaning Supervisor"))
			.andExpect(jsonPath("$.level").value(2))
			.andExpect(jsonPath("$.confidence").value(0.8));
	}

	@Test
	void returnsNoRoleAtTheTop() throws Exception {
		send(KEY, BODY.replace("\"fromLevel\": 1", "\"fromLevel\": 3")).andExpect(status().isOk())
			.andExpect(jsonPath("$.designation").value(nullValue()))
			.andExpect(jsonPath("$.level").value(nullValue()));
	}

	@Test
	void refusesABadRequest() throws Exception {
		send(KEY, "{\"text\": \" \", \"levels\": []}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.text").exists())
			.andExpect(jsonPath("$.errors.fromDesignation").exists())
			.andExpect(jsonPath("$.errors.fromLevel").exists())
			.andExpect(jsonPath("$.errors.levels").exists());
		send(KEY, BODY.replace("Head Waiter", "Tenant Admin")).andExpect(status().isBadRequest());
	}

	@Test
	void saysSoWhenTheEngineCannotAnswer() throws Exception {
		this.engine.willFail();

		send(KEY, BODY).andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.status").value(503));
	}

}
