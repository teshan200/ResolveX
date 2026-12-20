package com.resolvex.tenant.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SubscriptionAccessTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TenantRepository tenants;

	@Autowired
	private TenantUserRepository users;

	@Autowired
	private SubscriptionRepository subscriptions;

	@Autowired
	private TrialReminderJob reminders;

	@MockitoBean
	private JwtDecoder jwtDecoder;

	@MockitoBean
	private TrialReminderSender sender;

	private UUID tenantId;

	@BeforeEach
	void aCompanyAdmin() {
		this.tenantId = this.tenants
			.saveAndFlush(new Tenant(UUID.randomUUID(), "Spice Garden", TenantStatus.ACTIVE, Instant.now()))
			.getId();
		this.users.saveAndFlush(new TenantUser(UUID.randomUUID(), "gate-owner", this.tenantId,
				"gate-owner@example.com", "Marcus Vance", UserRole.TENANT_ADMIN, UserStatus.ACTIVE, Instant.now()));
		when(this.jwtDecoder.decode("tok")).thenReturn(Jwt.withTokenValue("tok")
			.header("alg", "RS256")
			.subject("gate-owner")
			.issuedAt(Instant.now())
			.expiresAt(Instant.now().plusSeconds(600))
			.build());
	}

	@Test
	void anExpiredTrialBlocksFeaturesButNotBillingOrRemovingAccess() throws Exception {
		trialEnding(Instant.now().minusSeconds(60));

		access("BLOCKED", "TRIAL_EXPIRED");
		this.mockMvc
			.perform(post("/api/v1/employee-accounts/" + UUID.randomUUID() + "/invitation")
				.header("Authorization", "Bearer tok"))
			.andExpect(status().isPaymentRequired());
		this.mockMvc.perform(get("/api/v1/subscription").header("Authorization", "Bearer tok"))
			.andExpect(status().isOk());
		this.mockMvc
			.perform(delete("/api/v1/employee-accounts/" + UUID.randomUUID()).header("Authorization", "Bearer tok"))
			.andExpect((result) -> assertThat(result.getResponse().getStatus()).isNotEqualTo(402));
	}

	@Test
	void aFailedPaymentHasSevenDaysOfGrace() {
		Instant now = Instant.now();
		Subscription subscription = Subscription.paid(this.tenantId, Plan.PRO, 5, Plan.PRO.monthlyPrice(5), now);
		subscription.changeStatus(SubscriptionStatus.PAST_DUE, now);
		// A later retry that fails again does not restart the clock.
		subscription.changeStatus(SubscriptionStatus.PAST_DUE, now.plus(Duration.ofDays(5)));

		assertThat(AccessDecision.of(subscription, now.plus(Duration.ofDays(6))).level())
			.isEqualTo(AccessDecision.Level.GRACE);
		assertThat(AccessDecision.of(subscription, now.plus(Duration.ofDays(8))).level())
			.isEqualTo(AccessDecision.Level.BLOCKED);
	}

	@Test
	void theReminderGoesOnceAndOnlyNearTheEnd() throws Exception {
		trialEnding(Instant.now().plus(Duration.ofDays(2)));

		access("FULL", "TRIALING");
		this.reminders.sendReminders();
		this.reminders.sendReminders();

		verify(this.sender, times(1)).send(eq("gate-owner@example.com"), any(), anyString(), anyString());
	}

	private void trialEnding(Instant end) {
		this.subscriptions.saveAndFlush(Subscription.trial(this.tenantId, Plan.BASIC, 2, end, Instant.now()));
	}

	private void access(String level, String reason) throws Exception {
		this.mockMvc.perform(get("/api/v1/subscription/access").header("Authorization", "Bearer tok"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.level").value(level))
			.andExpect(jsonPath("$.reason").value(reason));
	}

}
