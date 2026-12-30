package com.resolvex.org.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/** The internal key opens /internal and nothing else. There is no internal API yet, so "let in" means 404. */
@SpringBootTest(properties = "resolvex.internal.api-key=test-internal-key")
@AutoConfigureMockMvc
class InternalKeyTests {

	private static final String HEADER = "X-Internal-Key";

	@Autowired
	private MockMvc mockMvc;

	@Test
	void refusesAMissingOrWrongKey() throws Exception {
		this.mockMvc.perform(get("/internal/v1/anything"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.status").value(401));
		this.mockMvc.perform(get("/internal/v1/anything").header(HEADER, "wrong"))
			.andExpect(status().isUnauthorized());
		this.mockMvc.perform(get("/internal/v1/anything").header("Authorization", "Bearer token"))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void letsTheRightKeyIn() throws Exception {
		this.mockMvc.perform(get("/internal/v1/anything").header(HEADER, "test-internal-key"))
			.andExpect(status().isNotFound());
	}

	@Test
	void theKeyDoesNotOpenTheDashboardApi() throws Exception {
		this.mockMvc.perform(get("/api/v1/branches").header(HEADER, "test-internal-key"))
			.andExpect(status().isUnauthorized());
	}

}
