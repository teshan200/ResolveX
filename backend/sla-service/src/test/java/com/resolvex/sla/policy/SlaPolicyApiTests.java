package com.resolvex.sla.policy;

import static org.hamcrest.Matchers.contains;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

/** Reading and saving SLA policies, against the real database. Each test rolls back. */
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

	private static String row(String priority, Object acknowledge, Object resolve, Object warnAt) {
		return "{\"priority\":\"%s\",\"acknowledgeMinutes\":%s,\"resolveMinutes\":%s,\"warnAtPercent\":%s}"
			.formatted(priority, acknowledge, resolve, warnAt);
	}

	/** A body with the given High row and the other three at their defaults. */
	private static String withHigh(Object acknowledge, Object resolve, Object warnAt) {
		return body(row("Critical", 5, 30, 60), row("High", acknowledge, resolve, warnAt), row("Medium", 30, 120, 80),
				row("Normal", 60, 480, 90));
	}

	private static String body(String... rows) {
		return "{\"policies\":[" + String.join(",", rows) + "]}";
	}

	private ResultActions save(String body) throws Exception {
		return this.mockMvc.perform(put("/api/v1/sla-policies").header("Authorization", "Bearer token")
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}

	private String editorOf(String priority) {
		this.entityManager.flush();
		return this.jdbc.queryForObject("SELECT updated_by FROM sla_policies WHERE tenant_id = ? AND priority = ?",
				String.class, TENANT, priority);
	}

	@Test
	void savedTargetsAreReturnedAndKept() throws Exception {
		save(withHigh(20, 90, 70)).andExpect(status().isOk())
			.andExpect(jsonPath("$.policies[1].acknowledgeMinutes").value(20));
		this.entityManager.flush();
		this.entityManager.clear();

		read().andExpect(jsonPath("$.policies[*].acknowledgeMinutes", contains(5, 20, 30, 60)))
			.andExpect(jsonPath("$.policies[*].resolveMinutes", contains(30, 90, 120, 480)))
			.andExpect(jsonPath("$.policies[*].warnAtPercent", contains(60, 70, 80, 90)));
	}

	@Test
	void onlyTheChangedRowRecordsWhoChangedIt() throws Exception {
		save(withHigh(20, 90, 70)).andExpect(status().isOk());

		assertEquals("admin-sub", editorOf("HIGH"));
		assertNull(editorOf("CRITICAL"));
	}

	@Test
	void everyWrongValueIsNamedAndNothingIsSaved() throws Exception {
		read();

		save(body(row("Critical", 0, 30, 60), row("High", 45, 45, 80), row("Medium", 30, 43201, 49),
				row("Normal", "null", 480, 96)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors['Critical.acknowledgeMinutes']").value("Must be at least 1 minute"))
			.andExpect(jsonPath("$.errors['High.resolveMinutes']")
				.value("Resolve time must be longer than acknowledge time"))
			.andExpect(jsonPath("$.errors['Medium.resolveMinutes']").value("Must be 30 days or less"))
			.andExpect(jsonPath("$.errors['Medium.warnAtPercent']").value("Enter a value from 50% to 95%"))
			.andExpect(jsonPath("$.errors['Normal.acknowledgeMinutes']").value("Enter a time"))
			.andExpect(jsonPath("$.errors['Normal.warnAtPercent']").exists());

		read().andExpect(jsonPath("$.policies[*].acknowledgeMinutes", contains(5, 15, 30, 60)));
	}

	@Test
	void theLimitsThemselvesAreAllowed() throws Exception {
		save(withHigh(1, 43200, 50)).andExpect(status().isOk());
		save(withHigh(1, 2, 95)).andExpect(status().isOk());
	}

	@Test
	void everyPriorityMustBeSentExactlyOnce() throws Exception {
		String critical = row("Critical", 5, 30, 60);
		String high = row("High", 15, 45, 80);
		String medium = row("Medium", 30, 120, 80);
		for (String body : new String[] { body(critical, high, medium), body(critical, critical, high, medium),
				body(critical, high, medium, "null"), "{}" }) {
			save(body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.policies").exists());
		}
	}

	@Test
	void anUnknownPriorityOrAFractionOfAMinuteIsRefused() throws Exception {
		save(body(row("Urgent", 5, 30, 60))).andExpect(status().isBadRequest());
		save(withHigh(1.5, 45, 80)).andExpect(status().isBadRequest());
	}

	@Test
	void savingOneCompanyLeavesAnotherAlone() throws Exception {
		asTenantAdmin(OTHER_TENANT);
		read();

		asTenantAdmin(TENANT);
		save(withHigh(20, 90, 70)).andExpect(status().isOk());

		asTenantAdmin(OTHER_TENANT);
		read().andExpect(jsonPath("$.policies[1].acknowledgeMinutes").value(15));
	}

}
