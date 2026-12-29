package com.resolvex.tenant.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;

import com.resolvex.tenant.identity.IdentityUserClient;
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
class SuperAdminBootstrapTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TenantRepository tenants;

	@Autowired
	private TenantUserRepository users;

	@Autowired
	private PlatformTransactionManager transactions;

	@Autowired
	private Clock clock;

	@MockitoBean
	private JwtDecoder jwtDecoder;

	@MockitoBean
	private IdentityUserClient identity;

	/** The test database may already hold a real super admin; this removes it for the test, and the rollback restores it. */
	private void withoutSuperAdmins() {
		this.users.findAll().stream().filter((user) -> user.getRole() == UserRole.SUPER_ADMIN).forEach(this.users::delete);
		this.users.flush();
	}

	private SuperAdminBootstrap bootstrap(String email) {
		return new SuperAdminBootstrap(new SuperAdminProperties(email, "Some-Test-Pass-1!", "Platform Admin"),
				this.identity, this.tenants, this.users, this.transactions, this.clock);
	}

	@Test
	void createsTheFirstSuperAdminOnceAndTheyCanSignIn() throws Exception {
		withoutSuperAdmins();
		when(this.identity.createUser(any())).thenReturn("super-sub-1");

		assertThat(bootstrap("boss@resolvex.test").ensureSuperAdmin()).isEqualTo(SuperAdminBootstrap.Outcome.CREATED);
		assertThat(bootstrap("boss@resolvex.test").ensureSuperAdmin())
			.isEqualTo(SuperAdminBootstrap.Outcome.ALREADY_EXISTS);

		verify(this.identity, times(1)).createUser(any());
		assertThat(this.tenants.findByPlatformTrue()).isPresent();
		when(this.jwtDecoder.decode("tok")).thenReturn(Jwt.withTokenValue("tok")
			.header("alg", "RS256")
			.subject("super-sub-1")
			.issuedAt(Instant.now())
			.expiresAt(Instant.now().plusSeconds(600))
			.build());
		this.mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer tok"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.role").value("SUPER_ADMIN"));
	}

	@Test
	void refusesAnEmailThatAlreadyBelongsToACompany() {
		withoutSuperAdmins();
		UUID tenantId = this.tenants
			.saveAndFlush(new Tenant(UUID.randomUUID(), "Spice Garden", TenantStatus.ACTIVE, Instant.now()))
			.getId();
		this.users.saveAndFlush(new TenantUser(UUID.randomUUID(), "owner-sub", tenantId, "owner@resolvex.test",
				"Owner", UserRole.TENANT_ADMIN, UserStatus.ACTIVE, Instant.now()));

		assertThat(bootstrap("Owner@resolvex.test").ensureSuperAdmin()).isEqualTo(SuperAdminBootstrap.Outcome.REFUSED);
		verify(this.identity, never()).createUser(any());
	}

	@Test
	void doesNothingWithoutSettings() {
		assertThat(bootstrap(null).ensureSuperAdmin()).isEqualTo(SuperAdminBootstrap.Outcome.NOT_CONFIGURED);
	}

}
