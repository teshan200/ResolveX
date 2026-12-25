package com.resolvex.tenant.coupon;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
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
class CouponApiTests {

	private static final String URL = "/api/v1/platform/coupons";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TenantRepository tenants;

	@Autowired
	private TenantUserRepository users;

	@Autowired
	private CouponRedemptionRepository redemptions;

	@MockitoBean
	private JwtDecoder jwtDecoder;

	private final String marker = "Z" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

	private Tenant platform;

	@BeforeEach
	void aSuperAdmin() {
		this.platform = this.tenants.findByPlatformTrue()
			.orElseGet(() -> this.tenants.saveAndFlush(Tenant.platform(UUID.randomUUID(), "ResolveX", Instant.now())));
		person(this.platform, "root", UserRole.SUPER_ADMIN);
	}

	@Test
	void createsEditsPausesAndDeletesACoupon() throws Exception {
		String id = create(this.marker.toLowerCase(), 20).andExpect(status().isCreated())
			.andExpect(jsonPath("$.code").value(this.marker))
			.andReturn()
			.getResponse()
			.getContentAsString()
			.transform((body) -> JsonPath.read(body, "$.id"));

		send("root", put(URL + "/" + id), body(this.marker, 30)).andExpect(jsonPath("$.value").value(30));
		send("root", post(URL + "/" + id + "/pause"), null).andExpect(jsonPath("$.paused").value(true));
		send("root", post(URL + "/" + id + "/resume"), null).andExpect(jsonPath("$.paused").value(false));
		send("root", delete(URL + "/" + id), null).andExpect(status().isNoContent());
		send("root", get(URL + "/" + id), null).andExpect(status().isNotFound());
		create(this.marker, 10).andExpect(status().isCreated());
	}

	@Test
	void refusesABadOrRepeatedCoupon() throws Exception {
		create(this.marker, 20).andExpect(status().isCreated());
		create(this.marker, 20).andExpect(status().isConflict()).andExpect(jsonPath("$.errors.code").exists());
		create(this.marker + "B", 101).andExpect(status().isBadRequest());
		create("no spaces", 20).andExpect(status().isBadRequest());
		send("root", post(URL), body(this.marker + "C", 5).replace("null", "\"2020-01-01\""))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.expiresOn").exists());
	}

	@Test
	void aUsedCouponKeepsItsPromiseAndShowsWhoUsedIt() throws Exception {
		String id = JsonPath.read(create(this.marker, 20).andReturn().getResponse().getContentAsString(), "$.id");
		Tenant company = this.tenants.saveAndFlush(
				new Tenant(UUID.randomUUID(), "Spice " + this.marker, TenantStatus.ACTIVE, Instant.now()));
		this.redemptions.saveAndFlush(new CouponRedemption(UUID.fromString(id), company.getId(), "a@example.com",
				"basic", "NEW", new BigDecimal("2000.00"), "PAY-1", Instant.now()));

		send("root", put(URL + "/" + id), body(this.marker, 50)).andExpect(status().isConflict());
		send("root", put(URL + "/" + id), body(this.marker, 20).replace("\"Offer\"", "\"New words\""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.redemptions[0].companyName").value("Spice " + this.marker))
			.andExpect(jsonPath("$.redemptions[0].discountAmount").value(2000.00));
	}

	@Test
	void onlySuperAdminsMayUseIt() throws Exception {
		Tenant company = this.tenants.saveAndFlush(
				new Tenant(UUID.randomUUID(), "Spice " + this.marker, TenantStatus.ACTIVE, Instant.now()));
		person(company, "owner", UserRole.TENANT_ADMIN);

		send("owner", get(URL), null).andExpect(status().isForbidden());
		send("owner", post(URL), body(this.marker, 20)).andExpect(status().isForbidden());
		this.mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
	}

	@Test
	void tellsACompanyWhatACodeTakesOffTheFirstPayment() throws Exception {
		Tenant company = company("owner");
		create(this.marker, 20).andExpect(status().isCreated());

		String answer = quote("owner", this.marker.toLowerCase()).andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(this.marker))
			.andReturn()
			.getResponse()
			.getContentAsString();
		Number monthly = JsonPath.read(answer, "$.monthlyPrice");
		Number first = JsonPath.read(answer, "$.firstPayment");
		assertThat(first.doubleValue()).isEqualTo(monthly.doubleValue() * 0.8);
		quote("root", this.marker).andExpect(status().isForbidden());
		assertThat(company.getId()).isNotNull();
	}

	@Test
	void saysWhyACodeCannotBeUsed() throws Exception {
		Tenant company = company("owner");
		String id = JsonPath.read(create(this.marker, 100).andReturn().getResponse().getContentAsString(), "$.id");
		quote("owner", this.marker).andExpect(jsonPath("$.firstPayment").value(100.00));
		send("root", post(URL), body(this.marker + "R", 10).replace("\"ALL\"", "\"EXISTING\""));

		quote("owner", "NOSUCHCODE").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.code").value("This code is not valid."));
		quote("owner", this.marker + "R")
			.andExpect(jsonPath("$.message").value("This code is only for returning customers."));
		send("root", post(URL + "/" + id + "/pause"), null);
		quote("owner", this.marker).andExpect(status().isBadRequest());
		send("root", post(URL + "/" + id + "/resume"), null);
		this.redemptions.saveAndFlush(new CouponRedemption(UUID.fromString(id), company.getId(), "a@example.com",
				"basic", "NEW", new BigDecimal("1.00"), "PAY-2", Instant.now()));
		quote("owner", this.marker)
			.andExpect(jsonPath("$.message").value("Your company has already used this code."));
	}

	private Tenant company(String token) {
		Tenant company = this.tenants.saveAndFlush(
				new Tenant(UUID.randomUUID(), "Spice " + this.marker, TenantStatus.ACTIVE, Instant.now()));
		person(company, token, UserRole.TENANT_ADMIN);
		return company;
	}

	private ResultActions quote(String who, String code) throws Exception {
		return send(who, post("/api/v1/subscription/coupon"),
				"{\"planId\":\"basic\",\"outlets\":1,\"code\":\"" + code + "\"}");
	}

	private ResultActions create(String code, int percent) throws Exception {
		return send("root", post(URL), body(code, percent));
	}

	private static String body(String code, int percent) {
		return """
				{"code":"%s","description":"Offer","discountType":"PERCENT","value":%d,"audience":"ALL",\
				"expiresOn":null,"maxTenants":10}""".formatted(code, percent);
	}

	private ResultActions send(String who, MockHttpServletRequestBuilder request, String body) throws Exception {
		if (body != null) {
			request.contentType(MediaType.APPLICATION_JSON).content(body);
		}
		return this.mockMvc.perform(request.header("Authorization", "Bearer " + who));
	}

	private void person(Tenant tenant, String token, UserRole role) {
		String subject = token + "-" + this.marker;
		this.users.saveAndFlush(new TenantUser(UUID.randomUUID(), subject, tenant.getId(), subject + "@example.com", token,
				role, UserStatus.ACTIVE, Instant.now()));
		when(this.jwtDecoder.decode(token)).thenReturn(Jwt.withTokenValue(token)
			.header("alg", "RS256")
			.subject(subject)
			.issuedAt(Instant.now())
			.expiresAt(Instant.now().plusSeconds(600))
			.build());
	}

}
