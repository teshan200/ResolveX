package com.resolvex.tenant.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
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
class ExtendGraceTests {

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

	private UUID companyId;

	@BeforeEach
	void aSuperAdminAndACompany() {
		Tenant platform = this.tenants.findByPlatformTrue()
			.orElseGet(() -> this.tenants.saveAndFlush(Tenant.platform(UUID.randomUUID(), "ResolveX", Instant.now())));
		this.users.saveAndFlush(new TenantUser(UUID.randomUUID(), "grace-root", platform.getId(),
				"grace-root@example.com", "Root", UserRole.SUPER_ADMIN, UserStatus.ACTIVE, Instant.now()));
		when(this.jwtDecoder.decode("tok")).thenReturn(Jwt.withTokenValue("tok")
			.header("alg", "RS256")
			.subject("grace-root")
			.issuedAt(Instant.now())
			.expiresAt(Instant.now().plusSeconds(600))
			.build());
		this.companyId = this.tenants
			.saveAndFlush(new Tenant(UUID.randomUUID(), "Harbour Grill", TenantStatus.ACTIVE, Instant.now()))
			.getId();
	}

	@Test
	void reopensABlockedCompanyUpToThirtyDaysAndANewPaymentResetsIt() throws Exception {
		Subscription subscription = failedPayment(Duration.ofDays(10));
		assertThat(level(subscription)).isEqualTo(AccessDecision.Level.BLOCKED);

		extend(7).andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("PAST_DUE"))
			.andExpect(jsonPath("$.subscription.graceExtraDays").value(7));
		assertThat(level(subscription)).isEqualTo(AccessDecision.Level.GRACE);
		extend(23).andExpect(status().isOk());
		extend(1).andExpect(status().isBadRequest());

		subscription.activate(Plan.PRO, 5, Plan.PRO.monthlyPrice(5), "p-1", LocalDate.now(), Instant.now());
		assertThat(subscription.getGraceExtraDays()).isZero();
	}

	@Test
	void refusesTooFewDaysToReopenAndACompanyThatIsNotBehind() throws Exception {
		extend(5).andExpect(status().isConflict());
		Subscription subscription = failedPayment(Duration.ofDays(20));

		extend(3).andExpect(status().isBadRequest());
		extend(31).andExpect(status().isBadRequest());
		assertThat(level(subscription)).isEqualTo(AccessDecision.Level.BLOCKED);
	}

	@Test
	void aCompanyPayHereStillChargesCannotBeDeletedUntilCancelled() throws Exception {
		Subscription subscription = Subscription.paid(this.companyId, Plan.PRO, 5, Plan.PRO.monthlyPrice(5),
				Instant.now());
		subscription.activate(Plan.PRO, 5, Plan.PRO.monthlyPrice(5), "p-2", LocalDate.now(), Instant.now());
		subscription = this.subscriptions.saveAndFlush(subscription);

		remove().andExpect(status().isConflict());
		subscription.changeStatus(SubscriptionStatus.CANCELLED, Instant.now());
		remove().andExpect(status().isNoContent());
	}

	private ResultActions remove() throws Exception {
		return this.mockMvc.perform(delete("/api/v1/platform/companies/" + this.companyId)
			.header("Authorization", "Bearer tok")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"reason\":\"Closed\"}"));
	}

	private Subscription failedPayment(Duration ago) {
		Instant then = Instant.now().minus(ago);
		Subscription subscription = Subscription.paid(this.companyId, Plan.PRO, 5, Plan.PRO.monthlyPrice(5), then);
		subscription.changeStatus(SubscriptionStatus.PAST_DUE, then);
		return this.subscriptions.saveAndFlush(subscription);
	}

	private AccessDecision.Level level(Subscription subscription) {
		return AccessDecision.of(subscription, Instant.now()).level();
	}

	private ResultActions extend(int days) throws Exception {
		return this.mockMvc.perform(post("/api/v1/platform/companies/" + this.companyId + "/extend-grace")
			.header("Authorization", "Bearer tok")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"days\":" + days + ",\"reason\":\"Bank delay\"}"));
	}

}
