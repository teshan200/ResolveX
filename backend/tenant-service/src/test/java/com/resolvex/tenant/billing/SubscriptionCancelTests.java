package com.resolvex.tenant.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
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
import org.springframework.transaction.annotation.Transactional;

import com.resolvex.tenant.tenant.Tenant;
import com.resolvex.tenant.tenant.TenantRepository;
import com.resolvex.tenant.tenant.TenantStatus;
import com.resolvex.tenant.user.TenantUser;
import com.resolvex.tenant.user.TenantUserRepository;
import com.resolvex.tenant.user.UserRole;
import com.resolvex.tenant.user.UserStatus;

@SpringBootTest(properties = { "resolvex.payhere.app-id=test-app", "resolvex.payhere.app-secret=test-secret" })
@AutoConfigureMockMvc
@Transactional
class SubscriptionCancelTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TenantRepository tenants;

	@Autowired
	private TenantUserRepository users;

	@Autowired
	private SubscriptionRepository subscriptions;

	@MockitoBean
	private JwtDecoder jwtDecoder;

	@MockitoBean
	private PayHereSubscriptions payHere;

	private UUID tenantId;

	@BeforeEach
	void aPayingCompany() {
		this.tenantId = this.tenants
			.saveAndFlush(new Tenant(UUID.randomUUID(), "Spice Garden", TenantStatus.ACTIVE, Instant.now()))
			.getId();
		this.users.saveAndFlush(new TenantUser(UUID.randomUUID(), "cancel-owner", this.tenantId,
				"cancel-owner@example.com", "Marcus Vance", UserRole.TENANT_ADMIN, UserStatus.ACTIVE, Instant.now()));
		Subscription paid = Subscription.paid(this.tenantId, Plan.PRO, 5, Plan.PRO.monthlyPrice(5), Instant.now());
		paid.activate(Plan.PRO, 5, Plan.PRO.monthlyPrice(5), "420075032251", null, Instant.now());
		this.subscriptions.saveAndFlush(paid);
		when(this.jwtDecoder.decode("tok")).thenReturn(Jwt.withTokenValue("tok")
			.header("alg", "RS256")
			.subject("cancel-owner")
			.issuedAt(Instant.now())
			.expiresAt(Instant.now().plusSeconds(600))
			.build());
	}

	@Test
	void cancellingStopsChargesButKeepsThePaidMonth() throws Exception {
		this.mockMvc.perform(post("/api/v1/subscription/cancel").header("Authorization", "Bearer tok"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("CANCELLED"))
			.andExpect(jsonPath("$.cancellable").value(false));

		verify(this.payHere).cancel("420075032251");
		Subscription saved = this.subscriptions.findByTenantId(this.tenantId).orElseThrow();
		assertThat(AccessDecision.of(saved, Instant.now()).level()).isEqualTo(AccessDecision.Level.FULL);
		assertThat(AccessDecision.of(saved, Instant.now().plus(Duration.ofDays(32))).level())
			.isEqualTo(AccessDecision.Level.BLOCKED);
	}

	@Test
	void nothingChangesWhenPayHereDoesNotConfirm() throws Exception {
		doThrow(new IllegalStateException("down")).when(this.payHere).cancel("420075032251");

		this.mockMvc.perform(post("/api/v1/subscription/cancel").header("Authorization", "Bearer tok"))
			.andExpect(status().isServiceUnavailable());

		assertThat(this.subscriptions.findByTenantId(this.tenantId).orElseThrow().getStatus())
			.isEqualTo(SubscriptionStatus.ACTIVE);
	}

}
