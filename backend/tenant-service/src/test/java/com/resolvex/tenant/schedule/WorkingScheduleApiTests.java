package com.resolvex.tenant.schedule;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.DayOfWeek;
import java.time.Instant;
import java.util.Arrays;
import java.util.stream.Collectors;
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
class WorkingScheduleApiTests {

	private static final String URL = "/api/v1/working-schedule";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TenantRepository tenants;

	@Autowired
	private TenantUserRepository users;

	@MockitoBean
	private JwtDecoder jwtDecoder;

	private final String marker = UUID.randomUUID().toString().substring(0, 8);

	@BeforeEach
	void twoCompanies() {
		Tenant company = company();
		person(company, "owner", UserRole.TENANT_ADMIN);
		person(company, "manager", UserRole.BRANCH_MANAGER);
		person(company(), "stranger", UserRole.TENANT_ADMIN);
	}

	@Test
	void showsTheUsualHoursUntilOneIsSaved() throws Exception {
		send("owner", get(URL), null).andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(7))
			.andExpect(jsonPath("$[0].day").value("MONDAY"))
			.andExpect(jsonPath("$[0].open").value("09:00"))
			.andExpect(jsonPath("$[6].open").value("10:00"));
	}

	@Test
	void savesAndSavesAgain() throws Exception {
		send("owner", put(URL), week("11:00", "23:00", false)).andExpect(status().isOk());
		// A closing time before the opening time is a close after midnight.
		send("owner", put(URL), week("18:00", "01:00", false)).andExpect(status().isOk());

		send("owner", get(URL), null).andExpect(jsonPath("$[0].open").value("18:00"))
			.andExpect(jsonPath("$[6].close").value("01:00"));
		send("stranger", get(URL), null).andExpect(jsonPath("$[0].open").value("09:00"));
	}

	@Test
	void refusesAnIncompleteWeekOrEqualTimes() throws Exception {
		send("owner", put(URL), "{\"days\":[]}").andExpect(status().isBadRequest());
		send("owner", put(URL), week("09:00", "09:00", false)).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.days").value("Monday: opening and closing times cannot be the same"));
		send("owner", put(URL), week("09:00", "09:00", true)).andExpect(status().isOk());
		send("owner", put(URL), week("09:00", "10:00", false).replace("SUNDAY", "MONDAY"))
			.andExpect(status().isBadRequest());
	}

	@Test
	void letsOnlyTenantAdminsIn() throws Exception {
		send("manager", get(URL), null).andExpect(status().isForbidden());
		send("manager", put(URL), week("09:00", "10:00", false)).andExpect(status().isForbidden());
		this.mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
	}

	private static String week(String open, String close, boolean holiday) {
		return Arrays.stream(DayOfWeek.values())
			.map((day) -> "{\"day\":\"%s\",\"holiday\":%s,\"open\":\"%s\",\"close\":\"%s\"}".formatted(day, holiday,
					open, close))
			.collect(Collectors.joining(",", "{\"days\":[", "]}"));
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
