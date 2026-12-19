package com.resolvex.tenant.verification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.resolvex.tenant.identity.IdentityUserClient;
import com.resolvex.tenant.tenant.Tenant;
import com.resolvex.tenant.tenant.TenantRepository;
import com.resolvex.tenant.tenant.TenantStatus;
import com.resolvex.tenant.user.TenantUser;
import com.resolvex.tenant.user.TenantUserRepository;

/**
 * Registration followed by the link in the email, with the real security setup and database.
 * Only Asgardeo and the email delivery are mocked. Every test cleans up the rows it created.
 */
@SpringBootTest
@AutoConfigureMockMvc
class EmailVerificationFlowTests {

	private static final String DOMAIN = "@verification-test.example";

	private static final String LINK_START = "http://localhost:5173/verify-email/confirm?token=";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TenantRepository tenants;

	@Autowired
	private TenantUserRepository users;

	@Autowired
	private EmailVerificationRepository verifications;

	@MockitoBean
	private IdentityUserClient identity;

	@MockitoBean
	private VerificationEmailSender sender;

	@AfterEach
	void removeRowsCreatedByTheTest() {
		List<TenantUser> created = this.users.findAll().stream().filter((user) -> user.getEmail().endsWith(DOMAIN)).toList();
		this.users.deleteAll(created);
		this.users.flush();
		created.forEach((user) -> this.tenants.deleteById(user.getTenantId()));
	}

	@Test
	void registrationEmailsALinkAndUsingItActivatesTheTenant() throws Exception {
		String token = registerAndCaptureToken("flow");
		TenantUser admin = this.users.findByEmailIgnoreCase("flow" + DOMAIN).orElseThrow();
		assertThat(this.tenants.findById(admin.getTenantId()).orElseThrow().getStatus()).isEqualTo(TenantStatus.PENDING);
		assertThat(admin.getEmailVerifiedAt()).isNull();
		assertThat(this.verifications.findAll()).as("only the hash of the token is stored")
			.noneMatch((row) -> row.getTokenHash().equals(token) || row.getTokenHash().contains(token));

		verifyEmail(token).andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("ACTIVE"))
			.andExpect(jsonPath("$.email").value("flow" + DOMAIN))
			.andExpect(jsonPath("$.tenantId").value(admin.getTenantId().toString()));

		assertThat(this.tenants.findById(admin.getTenantId()).orElseThrow().getStatus()).isEqualTo(TenantStatus.ACTIVE);
		assertThat(this.users.findById(admin.getId()).orElseThrow().getEmailVerifiedAt()).isNotNull();
	}

	@Test
	void usingTheSameLinkTwiceIsHarmless() throws Exception {
		String token = registerAndCaptureToken("twice");

		verifyEmail(token).andExpect(status().isOk());
		verifyEmail(token).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
	}

	@Test
	void anUnknownTokenIsRefusedWithoutSayingWhy() throws Exception {
		verifyEmail("not-a-real-token").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").value("This verification link is invalid or has expired."))
			.andExpect(jsonPath("$.errors.token").exists());
	}

	@Test
	void anExpiredLinkDoesNotActivateTheTenant() throws Exception {
		registerAndCaptureToken("expired");
		TenantUser admin = this.users.findByEmailIgnoreCase("expired" + DOMAIN).orElseThrow();
		Instant past = Instant.now().minus(Duration.ofHours(2));
		this.verifications.saveAndFlush(new EmailVerification(UUID.randomUUID(), admin.getId(), sha256("old-token"),
				past.minus(Duration.ofDays(1)), past));

		verifyEmail("old-token").andExpect(status().isBadRequest());

		assertThat(this.tenants.findById(admin.getTenantId()).orElseThrow().getStatus()).isEqualTo(TenantStatus.PENDING);
	}

	@Test
	void aSuspendedTenantIsNotReactivatedByAVerificationLink() throws Exception {
		String token = registerAndCaptureToken("suspended");
		TenantUser admin = this.users.findByEmailIgnoreCase("suspended" + DOMAIN).orElseThrow();
		Tenant tenant = this.tenants.findById(admin.getTenantId()).orElseThrow();
		this.tenants.saveAndFlush(new Tenant(tenant.getId(), tenant.getCompanyName(), TenantStatus.SUSPENDED,
				tenant.getCreatedAt(), tenant.getTermsAcceptedAt()));

		verifyEmail(token).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SUSPENDED"));

		assertThat(this.tenants.findById(tenant.getId()).orElseThrow().getStatus()).isEqualTo(TenantStatus.SUSPENDED);
	}

	@Test
	void resendingRightAfterRegistrationIsHeldBackByTheCooldownButStillAnswers202() throws Exception {
		registerAndCaptureToken("cooldown");

		resend("cooldown" + DOMAIN).andExpect(status().isAccepted());

		verify(this.sender, times(1)).send(anyString(), anyString(), anyString(), any());
	}

	@Test
	void resendForAnUnknownEmailAnswers202AndSendsNothing() throws Exception {
		resend("nobody" + DOMAIN).andExpect(status().isAccepted());

		verify(this.sender, never()).send(anyString(), anyString(), anyString(), any());
	}

	@Test
	void resendForAnAlreadyActiveTenantSendsNothing() throws Exception {
		String token = registerAndCaptureToken("active");
		verifyEmail(token).andExpect(status().isOk());

		resend("active" + DOMAIN).andExpect(status().isAccepted());

		verify(this.sender, times(1)).send(anyString(), anyString(), anyString(), any());
	}

	@Test
	void theRequestsAreValidatedOnTheServer() throws Exception {
		this.mockMvc.perform(post("/api/v1/tenants/verify-email").contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.token").exists());
		this.mockMvc.perform(post("/api/v1/tenants/resend-verification").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"nope\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.email").exists());
	}

	@Test
	void registrationStillSucceedsWhenTheEmailCannotBeSent() throws Exception {
		doThrow(new IllegalStateException("smtp down")).when(this.sender).send(anyString(), anyString(), anyString(), any());
		when(this.identity.createUser(any())).thenReturn("idp-" + UUID.randomUUID());

		register("nomail").andExpect(status().isCreated());

		assertThat(this.users.existsByEmailIgnoreCase("nomail" + DOMAIN)).isTrue();
	}

	private String registerAndCaptureToken(String name) throws Exception {
		when(this.identity.createUser(any())).thenReturn("idp-" + UUID.randomUUID());
		register(name).andExpect(status().isCreated());

		ArgumentCaptor<String> link = ArgumentCaptor.forClass(String.class);
		verify(this.sender).send(eq(name + DOMAIN), eq("Marcus"), link.capture(), eq(Duration.ofHours(24)));
		assertThat(link.getValue()).startsWith(LINK_START);
		return link.getValue().substring(LINK_START.length());
	}

	private ResultActions register(String name) throws Exception {
		return this.mockMvc.perform(post("/api/v1/tenants/register").contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"companyName":"Spice Garden","adminName":"Marcus Vance","phone":"+94771234567",
					"email":"%s","password":"Str0ngPass","acceptTerms":true}
					""".formatted(name + DOMAIN)));
	}

	private ResultActions verifyEmail(String token) throws Exception {
		return this.mockMvc.perform(post("/api/v1/tenants/verify-email").contentType(MediaType.APPLICATION_JSON)
			.content("{\"token\":\"" + token + "\"}"));
	}

	private ResultActions resend(String email) throws Exception {
		return this.mockMvc.perform(post("/api/v1/tenants/resend-verification").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + email + "\"}"));
	}

	private static String sha256(String value) throws Exception {
		return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
	}

}
