package com.resolvex.tenant.platform;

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
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.resolvex.tenant.tenant.Tenant;
import com.resolvex.tenant.tenant.TenantRepository;
import com.resolvex.tenant.tenant.TenantStatus;
import com.resolvex.tenant.user.TenantUser;
import com.resolvex.tenant.user.TenantUserRepository;
import com.resolvex.tenant.user.UserRole;
import com.resolvex.tenant.user.UserStatus;

/** Runs against the real database, which may hold other companies, so every check searches a unique name. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CompanyApiTests {

	private static final String URL = "/api/v1/platform/companies";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TenantRepository tenants;

	@Autowired
	private TenantUserRepository users;

	@MockitoBean
	private JwtDecoder jwtDecoder;

	private final String marker = "zz" + UUID.randomUUID().toString().substring(0, 8);

	private Tenant platform;

	@BeforeEach
	void aSuperAdmin() {
		this.platform = this.tenants.findByPlatformTrue()
			.orElseGet(() -> this.tenants.saveAndFlush(Tenant.platform(UUID.randomUUID(), "ResolveX", Instant.now())));
		person(this.platform, "root", UserRole.SUPER_ADMIN);
	}

	@Test
	void listsACompanyWithItsAdministratorAndUserCount() throws Exception {
		Tenant company = company("Spice " + this.marker, TenantStatus.ACTIVE);
		person(company, "owner", UserRole.TENANT_ADMIN);
		person(company, "cook", UserRole.STAFF);

		search("root", this.marker).andExpect(status().isOk())
			.andExpect(jsonPath("$.total").value(1))
			.andExpect(jsonPath("$.companies[0].status").value("ACTIVE"))
			.andExpect(jsonPath("$.companies[0].users").value(2))
			.andExpect(jsonPath("$.companies[0].admin.email").value(email("owner")))
			.andExpect(jsonPath("$.companies[0].subscription").doesNotExist());
	}

	@Test
	void filtersByStatusAndHidesDeletedAndPlatformCompanies() throws Exception {
		company("Open " + this.marker, TenantStatus.ACTIVE);
		company("Held " + this.marker, TenantStatus.SUSPENDED);
		Tenant gone = company("Gone " + this.marker, TenantStatus.DELETED);

		search("root", this.marker).andExpect(jsonPath("$.total").value(2));
		this.mockMvc
			.perform(get(URL).param("search", this.marker).param("status", "SUSPENDED")
				.header("Authorization", "Bearer root"))
			.andExpect(jsonPath("$.total").value(1))
			.andExpect(jsonPath("$.companies[0].name").value("Held " + this.marker));
		open("root", gone.getId()).andExpect(status().isNotFound());
		open("root", this.platform.getId()).andExpect(status().isNotFound());
	}

	@Test
	void onlySuperAdminsMayLook() throws Exception {
		Tenant company = company("Spice " + this.marker, TenantStatus.ACTIVE);
		person(company, "owner", UserRole.TENANT_ADMIN);

		search("owner", this.marker).andExpect(status().isForbidden());
		open("owner", company.getId()).andExpect(status().isForbidden());
		this.mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
	}

	private Tenant company(String name, TenantStatus state) {
		return this.tenants.saveAndFlush(new Tenant(UUID.randomUUID(), name, state, Instant.now()));
	}

	private String email(String who) {
		return who + "-" + this.marker + "@example.com";
	}

	/** Creates the person and makes the token of the same name sign them in. */
	private void person(Tenant tenant, String who, UserRole role) {
		String subject = who + "-" + this.marker;
		this.users.saveAndFlush(new TenantUser(UUID.randomUUID(), subject, tenant.getId(), email(who), "Test Person",
				role, UserStatus.ACTIVE, Instant.now()));
		when(this.jwtDecoder.decode(who)).thenReturn(Jwt.withTokenValue(who)
			.header("alg", "RS256")
			.subject(subject)
			.issuedAt(Instant.now())
			.expiresAt(Instant.now().plusSeconds(600))
			.build());
	}

	private ResultActions search(String token, String term) throws Exception {
		return this.mockMvc.perform(get(URL).param("search", term).header("Authorization", "Bearer " + token));
	}

	private ResultActions open(String token, UUID id) throws Exception {
		return this.mockMvc.perform(get(URL + "/" + id).header("Authorization", "Bearer " + token));
	}

}
