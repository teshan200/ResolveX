package com.resolvex.tenant.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

/** Made-up merchant values: these tests never talk to PayHere. */
@SpringBootTest(properties = { "resolvex.payhere.merchant-id=1000000", "resolvex.payhere.merchant-secret=test-secret" })
@AutoConfigureMockMvc
@Transactional
class BillingApiTests {

	private static final String MERCHANT = "1000000";

	private static final String SECRET = "test-secret";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TenantRepository tenants;

	@Autowired
	private TenantUserRepository users;

	@Autowired
	private SubscriptionRepository subscriptions;

	@Autowired
	private PaymentOrderRepository orders;

	@MockitoBean
	private JwtDecoder jwtDecoder;

	private UUID tenantId;

	@BeforeEach
	void aCompanyAdmin() {
		this.tenantId = this.tenants
			.saveAndFlush(new Tenant(UUID.randomUUID(), "Spice Garden", TenantStatus.ACTIVE, Instant.now()))
			.getId();
		this.users.saveAndFlush(new TenantUser(UUID.randomUUID(), "billing-owner", this.tenantId,
				"billing-owner@example.com", "Marcus Vance", "0771234567", UserRole.TENANT_ADMIN, UserStatus.ACTIVE,
				Instant.now()));
		when(this.jwtDecoder.decode("tok")).thenReturn(Jwt.withTokenValue("tok")
			.header("alg", "RS256")
			.subject("billing-owner")
			.issuedAt(Instant.now())
			.expiresAt(Instant.now().plusSeconds(600))
			.build());
	}

	@Test
	void aTrialStartsOnceAndPlanLimitsAreEnforced() throws Exception {
		current().andExpect(jsonPath("$.status").value("NONE"));
		send("/api/v1/subscription/trial", "{\"planId\":\"basic\",\"outlets\":4}").andExpect(status().isBadRequest());
		send("/api/v1/subscription/trial", "{\"planId\":\"enterprise\",\"outlets\":27}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("TRIALING"))
			.andExpect(jsonPath("$.amount").value(56000.0));
		send("/api/v1/subscription/trial", "{\"planId\":\"pro\",\"outlets\":5}").andExpect(status().isConflict());
	}

	@Test
	void checkoutIsSignedAndUsesTheServersPrice() throws Exception {
		send("/api/v1/subscription/checkout",
				"{\"planId\":\"pro\",\"outlets\":5,\"address\":\"1 Galle Road\",\"city\":\"Colombo\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.fields.amount").value("30000.00"))
			.andExpect(jsonPath("$.fields.recurrence").value("1 Month"))
			.andExpect(jsonPath("$.fields.hash").isNotEmpty())
			.andExpect(jsonPath("$.fields.merchant_secret").doesNotExist());
	}

	@Test
	void onlyACorrectlySignedNotificationActivatesTheSubscription() throws Exception {
		PaymentOrder order = this.orders
			.saveAndFlush(new PaymentOrder(this.tenantId, Plan.PRO, 5, "LKR", Instant.now()));
		String id = order.getId().toString();

		notify(id, "30000.00", "2", "forged").andExpect(status().isForbidden());
		assertThat(this.subscriptions.findByTenantId(this.tenantId)).isEmpty();

		notify(id, "1.00", "2", sign(id, "1.00", "2")).andExpect(status().isBadRequest());

		notify(id, "30000.00", "2", sign(id, "30000.00", "2")).andExpect(status().isOk());
		notify(id, "30000.00", "2", sign(id, "30000.00", "2")).andExpect(status().isOk());
		current().andExpect(jsonPath("$.status").value("ACTIVE")).andExpect(jsonPath("$.planId").value("pro"));
	}

	@Test
	void theSubscriptionNeedsASignedInUser() throws Exception {
		this.mockMvc.perform(get("/api/v1/subscription")).andExpect(status().isUnauthorized());
	}

	private String sign(String orderId, String amount, String statusCode) {
		return PayHereSignature.notification(MERCHANT, orderId, amount, "LKR", statusCode, SECRET);
	}

	private ResultActions notify(String orderId, String amount, String statusCode, String signature) throws Exception {
		return this.mockMvc.perform(post("/public/v1/payhere/notify").contentType(MediaType.APPLICATION_FORM_URLENCODED)
			.param("merchant_id", MERCHANT)
			.param("order_id", orderId)
			.param("payment_id", "pay-1")
			.param("subscription_id", "sub-1")
			.param("payhere_amount", amount)
			.param("payhere_currency", "LKR")
			.param("status_code", statusCode)
			.param("md5sig", signature));
	}

	private ResultActions current() throws Exception {
		return this.mockMvc.perform(get("/api/v1/subscription").header("Authorization", "Bearer tok"));
	}

	private ResultActions send(String path, String json) throws Exception {
		return this.mockMvc.perform(
				post(path).header("Authorization", "Bearer tok").contentType(MediaType.APPLICATION_JSON).content(json));
	}

}
