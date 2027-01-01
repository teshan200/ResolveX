package com.resolvex.sla.policy;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** Reading a company's policies with the internal key, against the real database. Each test rolls back. */
@SpringBootTest(properties = "resolvex.internal.api-key=test-internal-key")
@AutoConfigureMockMvc
@Transactional
class InternalSlaPolicyApiTests {

	private static final String HEADER = "X-Internal-Key";

	private static final String KEY = "test-internal-key";

	private static final String URL = "/internal/v1/tenants/{tenant}/sla-policies";

	private final UUID tenant = UUID.randomUUID();

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbc;

	private ResultActions read(UUID company) throws Exception {
		return this.mockMvc.perform(get(URL, company).header(HEADER, KEY)).andExpect(status().isOk());
	}

	@Test
	void aCompanyThatNeverOpenedItsPoliciesHasTheDefaults() throws Exception {
		read(this.tenant).andExpect(jsonPath("$.policies[*].priority", contains("Critical", "High", "Medium", "Normal")))
			.andExpect(jsonPath("$.policies[*].acknowledgeMinutes", contains(5, 15, 30, 60)))
			.andExpect(jsonPath("$.policies[*].resolveMinutes", contains(30, 45, 120, 480)))
			.andExpect(jsonPath("$.policies[*].warnAtPercent", contains(60, 80, 80, 90)));
	}

	@Test
	void givesTheCompanysOwnTargetsAndNobodyElses() throws Exception {
		this.jdbc.update("INSERT INTO sla_policies (tenant_id, priority, acknowledge_minutes, resolve_minutes, "
				+ "warn_at_percent) VALUES (?, 'CRITICAL', 2, 20, 50)", this.tenant);

		read(this.tenant).andExpect(jsonPath("$.policies[0].acknowledgeMinutes").value(2))
			.andExpect(jsonPath("$.policies[0].resolveMinutes").value(20));
		read(UUID.randomUUID()).andExpect(jsonPath("$.policies[0].acknowledgeMinutes").value(5));
	}

	@Test
	void refusesACallerWithoutTheKey() throws Exception {
		this.mockMvc.perform(get(URL, this.tenant))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.status").value(401));
		this.mockMvc.perform(get(URL, this.tenant).header(HEADER, "wrong")).andExpect(status().isUnauthorized());
		// A signed-in user's token is not a way in either.
		this.mockMvc.perform(get(URL, this.tenant).header("Authorization", "Bearer token"))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void theKeyCannotChangePoliciesOrOpenTheDashboardApi() throws Exception {
		this.mockMvc.perform(put(URL, this.tenant).header(HEADER, KEY)).andExpect(status().isMethodNotAllowed());
		this.mockMvc.perform(get("/api/v1/sla-policies").header(HEADER, KEY)).andExpect(status().isUnauthorized());
	}

}
