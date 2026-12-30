package com.resolvex.ai.api;

import com.resolvex.ai.triage.Assessment;
import com.resolvex.ai.triage.FakeTriageEngine;
import com.resolvex.ai.triage.Priority;
import com.resolvex.ai.triage.Sentiment;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TriageApiTests.Fake.class)
class TriageApiTests {

	@TestConfiguration
	static class Fake {

		@Bean
		@Primary
		FakeTriageEngine fakeTriageEngine() {
			return new FakeTriageEngine();
		}

	}

	private static final String KEY = "test-internal-key";

	private static final String BODY = """
			{"text": "My bill was wrong", "levels": [{"level": 1, "designations": ["Cashier"]}]}""";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private FakeTriageEngine engine;

	private ResultActions send(String key, String body) throws Exception {
		var request = post("/internal/v1/triage").contentType(MediaType.APPLICATION_JSON).content(body);
		if (key != null) {
			request.header("X-Internal-Key", key);
		}
		return this.mvc.perform(request);
	}

	@Test
	void refusesACallerWithoutTheKey() throws Exception {
		send(null, BODY).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.status").value(401));
		send("wrong-key", BODY).andExpect(status().isUnauthorized());
	}

	@Test
	void returnsWhoGetsAComplaint() throws Exception {
		this.engine
			.willAnswer(new Assessment(Sentiment.COMPLAINT, "Cashier", null, false, Priority.HIGH, 0.9));

		send(KEY, BODY).andExpect(status().isOk())
			.andExpect(jsonPath("$.sentiment").value("COMPLAINT"))
			.andExpect(jsonPath("$.assignedDesignation").value("Cashier"))
			.andExpect(jsonPath("$.assignedLevel").value(1))
			.andExpect(jsonPath("$.priority").value("HIGH"))
			.andExpect(jsonPath("$.needsReview").value(false));
	}

	@Test
	void refusesABadRequest() throws Exception {
		send(KEY, "{\"text\": \" \", \"levels\": []}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.text").exists())
			.andExpect(jsonPath("$.errors.levels").exists());
		send(KEY, BODY.replace("Cashier", "Tenant Admin")).andExpect(status().isBadRequest());
	}

	@Test
	void saysSoWhenTheEngineCannotAnswer() throws Exception {
		this.engine.willFail();

		send(KEY, BODY).andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.status").value(503));
	}

}
