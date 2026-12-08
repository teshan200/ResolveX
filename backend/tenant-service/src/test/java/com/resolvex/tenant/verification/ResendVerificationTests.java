package com.resolvex.tenant.verification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.resolvex.tenant.identity.IdentityUserClient;
import com.resolvex.tenant.tenant.TenantRepository;
import com.resolvex.tenant.tenant.TenantStatus;
import com.resolvex.tenant.user.TenantUser;
import com.resolvex.tenant.user.TenantUserRepository;

/** Resend once the cooldown has passed (set to zero here): a new link replaces the old one. */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "resolvex.verification.resend-cooldown=0s")
class ResendVerificationTests {

	private static final String DOMAIN = "@resend-test.example";

	private static final String LINK_START = "http://localhost:5173/verify-email/confirm?token=";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TenantRepository tenants;

	@Autowired
	private TenantUserRepository users;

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
	void aNewLinkReplacesTheOldOneAndActivatesTheTenant() throws Exception {
		when(this.identity.createUser(any())).thenReturn("idp-" + UUID.randomUUID());
		this.mockMvc.perform(post("/api/v1/tenants/register").contentType(MediaType.APPLICATION_JSON).content("""
				{"companyName":"Lotus Tea","adminName":"Tharushi Peiris","phone":"+94771234567",
				"email":"again%s","password":"Str0ngPass","acceptTerms":true}
				""".formatted(DOMAIN))).andExpect(status().isCreated());

		this.mockMvc.perform(post("/api/v1/tenants/resend-verification").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"AGAIN" + DOMAIN + "\"}")).andExpect(status().isAccepted());

		ArgumentCaptor<String> links = ArgumentCaptor.forClass(String.class);
		verify(this.sender, times(2)).send(anyString(), anyString(), links.capture(), any());
		String oldToken = links.getAllValues().get(0).substring(LINK_START.length());
		String newToken = links.getAllValues().get(1).substring(LINK_START.length());
		assertThat(newToken).isNotEqualTo(oldToken);

		verifyEmail(oldToken, 400);
		verifyEmail(newToken, 200);
		TenantUser admin = this.users.findByEmailIgnoreCase("again" + DOMAIN).orElseThrow();
		assertThat(this.tenants.findById(admin.getTenantId()).orElseThrow().getStatus()).isEqualTo(TenantStatus.ACTIVE);
	}

	private void verifyEmail(String token, int expectedStatus) throws Exception {
		this.mockMvc.perform(post("/api/v1/tenants/verify-email").contentType(MediaType.APPLICATION_JSON)
			.content("{\"token\":\"" + token + "\"}")).andExpect(status().is(expectedStatus));
	}

}
