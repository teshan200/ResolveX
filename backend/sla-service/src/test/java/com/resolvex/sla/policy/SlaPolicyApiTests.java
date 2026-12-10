package com.resolvex.sla.policy;

import static org.hamcrest.Matchers.contains;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.resolvex.sla.identity.Caller;
import com.resolvex.sla.identity.TenantServiceClient;

import jakarta.persistence.EntityManager;

/** Reading SLA policies, against the real database. Each test rolls back. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SlaPolicyApiTests {

	private static final UUID TENANT = UUID.randomUUID();

	private static final UUID OTHER_TENANT = UUID.randomUUID();

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private EntityManager entityManager;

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

	private ResultActions read() throws Exception {
		return this.mockMvc.perform(get("/api/v1/sla-policies").header("Authorization", "Bearer token"))
			.andExpect(status().isOk());
	}

	/** Changes a row behind JPA's back. The whole test is one transaction, so forget what JPA has already loaded. */
	private void edit(String sql, Object... values) {
		this.jdbc.update(sql, values);
		this.entityManager.clear();
	}

	private int rowsOf(UUID tenant) {
		return this.jdbc.queryForObject("SELECT count(*) FROM sla_policies WHERE tenant_id = ?", Integer.class, tenant);
	}

	@Test
	void aNewCompanyGetsTheDefaultsMostUrgentFirstAndTheyAreSaved() throws Exception {
		assertEquals(0, rowsOf(TENANT));

		read().andExpect(jsonPath("$.policies[*].priority", contains("Critical", "High", "Medium", "Normal")))
			.andExpect(jsonPath("$.policies[*].acknowledgeMinutes", contains(5, 15, 30, 60)))
			.andExpect(jsonPath("$.policies[*].resolveMinutes", contains(30, 45, 120, 480)))
			.andExpect(jsonPath("$.policies[*].warnAtPercent", contains(60, 80, 80, 90)));

		assertEquals(4, rowsOf(TENANT));
	}

	@Test
	void readingAgainAddsNothingAndKeepsWhatWasEdited() throws Exception {
		read();
		edit("UPDATE sla_policies SET acknowledge_minutes = 10 WHERE tenant_id = ? AND priority = 'HIGH'",
				TENANT);

		read().andExpect(jsonPath("$.policies[1].acknowledgeMinutes").value(10));

		assertEquals(4, rowsOf(TENANT));
	}

	@Test
	void aMissingPriorityIsFilledInWithoutTouchingTheOthers() throws Exception {
		this.jdbc.update("INSERT INTO sla_policies (tenant_id, priority, acknowledge_minutes, resolve_minutes, "
				+ "warn_at_percent) VALUES (?, 'CRITICAL', 2, 20, 50)", TENANT);

		read().andExpect(jsonPath("$.policies[*].acknowledgeMinutes", contains(2, 15, 30, 60)));
	}

	@Test
	void anotherCompanyHasItsOwnPolicies() throws Exception {
		read();
		edit("UPDATE sla_policies SET warn_at_percent = 55 WHERE tenant_id = ?", TENANT);

		asTenantAdmin(OTHER_TENANT);

		read().andExpect(jsonPath("$.policies[*].warnAtPercent", contains(60, 80, 80, 90)));
	}

}
