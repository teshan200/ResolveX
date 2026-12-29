package com.resolvex.tenant.closure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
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
import com.resolvex.tenant.tenant.Tenant;
import com.resolvex.tenant.tenant.TenantRepository;
import com.resolvex.tenant.tenant.TenantStatus;
import com.resolvex.tenant.user.TenantUser;
import com.resolvex.tenant.user.TenantUserRepository;
import com.resolvex.tenant.user.UserRole;
import com.resolvex.tenant.user.UserStatus;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ClosureApiTests {

	private static final String URL = "/api/v1/closure-dates";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TenantRepository tenants;

	@Autowired
	private TenantUserRepository users;

	@Autowired
	private ClosureDateRepository closures;

	@Autowired
	private ClosureCleanupJob cleanup;

	@MockitoBean
	private JwtDecoder jwtDecoder;

	private final String marker = UUID.randomUUID().toString().substring(0, 8);

	/** Far enough ahead that the clock cannot catch up with them during a test. */
	private final LocalDate soon = LocalDate.now(ClosureService.ZONE).plusDays(10);

	private final LocalDate later = this.soon.plusDays(10);

	private Tenant company;

	@BeforeEach
	void twoCompanies() {
		Tenant company = company();
		this.company = company;
		person(company, "owner", UserRole.TENANT_ADMIN);
		person(company, "manager", UserRole.BRANCH_MANAGER);
		person(company(), "stranger", UserRole.TENANT_ADMIN);
	}

	@Test
	void addsAndListsTheNearestDateFirst() throws Exception {
		send("owner", post(URL), allDay(this.later, "Poya day")).andExpect(status().isCreated());
		send("owner", post(URL), """
				{"date":"%s","allDay":false,"periods":[{"from":"16:00","to":"20:00"},{"from":"08:00","to":"09:00"}]}"""
			.formatted(this.soon)).andExpect(status().isCreated());

		send("owner", get(URL), null).andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(2))
			.andExpect(jsonPath("$[0].date").value(this.soon.toString()))
			.andExpect(jsonPath("$[0].periods[0].from").value("08:00"))
			.andExpect(jsonPath("$[0].periods[1].to").value("20:00"))
			.andExpect(jsonPath("$[0].remarks").value(""))
			.andExpect(jsonPath("$[1].remarks").value("Poya day"));
	}

	@Test
	void editsAndDeletes() throws Exception {
		String id = id(send("owner", post(URL), """
				{"date":"%s","allDay":false,"periods":[{"from":"08:00","to":"09:00"}]}""".formatted(this.soon)));

		// The same start time is kept, which must not clash with the row being replaced.
		send("owner", put(URL + "/" + id), """
				{"date":"%s","allDay":false,"periods":[{"from":"08:00","to":"10:00"}],"remarks":"  Repairs "}"""
			.formatted(this.soon)).andExpect(status().isOk())
			.andExpect(jsonPath("$.periods.length()").value(1))
			.andExpect(jsonPath("$.periods[0].to").value("10:00"))
			.andExpect(jsonPath("$.remarks").value("Repairs"));
		send("owner", put(URL + "/" + id), allDay(this.later, "")).andExpect(status().isOk())
			.andExpect(jsonPath("$.date").value(this.later.toString()))
			.andExpect(jsonPath("$.periods.length()").value(0));

		send("owner", delete(URL + "/" + id), null).andExpect(status().isNoContent());
		send("owner", get(URL), null).andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	void allowsOneEntryPerDate() throws Exception {
		send("owner", post(URL), allDay(this.soon, "")).andExpect(status().isCreated());
		String other = id(send("owner", post(URL), allDay(this.later, "")));

		send("owner", post(URL), allDay(this.soon, "")).andExpect(status().isConflict())
			.andExpect(jsonPath("$.errors.date").exists());
		send("owner", put(URL + "/" + other), allDay(this.soon, "")).andExpect(status().isConflict());
		send("stranger", post(URL), allDay(this.soon, "")).andExpect(status().isCreated());
	}

	@Test
	void refusesBadRequests() throws Exception {
		send("owner", post(URL), allDay(LocalDate.now(ClosureService.ZONE).minusDays(1), ""))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.date").exists());
		send("owner", post(URL), "{\"allDay\":true}").andExpect(status().isBadRequest());
		send("owner", post(URL), allDay(this.soon, "x".repeat(201))).andExpect(status().isBadRequest());
		send("owner", post(URL), """
				{"date":"%s","allDay":false,"periods":[{"from":"08:00"}]}""".formatted(this.soon))
			.andExpect(status().isBadRequest());
	}

	@Test
	void keepsCompaniesApartAndLetsOnlyTenantAdminsIn() throws Exception {
		String id = id(send("owner", post(URL), allDay(this.soon, "")));

		send("stranger", get(URL), null).andExpect(jsonPath("$.length()").value(0));
		send("stranger", put(URL + "/" + id), allDay(this.later, "")).andExpect(status().isNotFound());
		send("stranger", delete(URL + "/" + id), null).andExpect(status().isNotFound());
		send("manager", get(URL), null).andExpect(status().isForbidden());
		send("manager", post(URL), allDay(this.later, "")).andExpect(status().isForbidden());
		this.mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
	}

	@Test
	void hidesAndRemovesDatesThatHavePassed() throws Exception {
		LocalDate today = LocalDate.now(ClosureService.ZONE);
		// The API refuses past dates, so this one is stored directly. It has hours, to remove those too.
		ClosureDate past = this.closures.saveAndFlush(new ClosureDate(this.company.getId(),
				new ClosureDetails(today.minusDays(1), false,
						List.of(new ClosurePeriod(LocalTime.of(8, 0), LocalTime.of(9, 0))), ""),
				Instant.now()));
		send("owner", post(URL), allDay(today, "Today")).andExpect(status().isCreated());

		send("owner", get(URL), null).andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].remarks").value("Today"));
		send("owner", put(URL + "/" + past.getId()), allDay(this.soon, "")).andExpect(status().isNotFound());

		this.cleanup.removePastDates();

		assertThat(this.closures.findById(past.getId())).isEmpty();
		send("owner", get(URL), null).andExpect(jsonPath("$.length()").value(1));
	}

	private static String allDay(LocalDate date, String remarks) {
		return "{\"date\":\"%s\",\"allDay\":true,\"remarks\":\"%s\"}".formatted(date, remarks);
	}

	private static String id(ResultActions created) throws Exception {
		return JsonPath.read(created.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(),
				"$.id");
	}

	private Tenant company() {
		return this.tenants
			.saveAndFlush(new Tenant(UUID.randomUUID(), "Spice " + this.marker, TenantStatus.ACTIVE, Instant.now()));
	}

	private ResultActions send(String who, MockHttpServletRequestBuilder request, String body) throws Exception {
		if (body != null) {
			request.contentType(MediaType.APPLICATION_JSON).content(body);
		}
		return this.mockMvc.perform(request.header("Authorization", "Bearer " + who));
	}

	private void person(Tenant tenant, String token, UserRole role) {
		String subject = token + "-" + this.marker;
		this.users.saveAndFlush(new TenantUser(UUID.randomUUID(), subject, tenant.getId(), subject + "@example.com",
				token, role, UserStatus.ACTIVE, Instant.now()));
		when(this.jwtDecoder.decode(token)).thenReturn(Jwt.withTokenValue(token)
			.header("alg", "RS256")
			.subject(subject)
			.issuedAt(Instant.now())
			.expiresAt(Instant.now().plusSeconds(600))
			.build());
	}

}
