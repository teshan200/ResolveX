package com.resolvex.tenant.passwordreset;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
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
class PasswordResetApiTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TenantRepository tenants;

	@Autowired
	private TenantUserRepository users;

	@MockitoBean
	private IdentityUserClient identity;

	@MockitoBean
	private PasswordResetSender sender;

	@Test
	void anUnknownEmailGetsTheSameAnswerAndNoEmail() throws Exception {
		send("/api/v1/password-resets", "{\"email\":\"nobody@example.com\"}").andExpect(status().isAccepted());
		verifyNoInteractions(this.sender);
	}

	@Test
	void theLinkSetsTheNewPasswordOnce() throws Exception {
		Tenant tenant = this.tenants
			.saveAndFlush(new Tenant(UUID.randomUUID(), "Spice Garden", TenantStatus.ACTIVE, Instant.now()));
		this.users.saveAndFlush(new TenantUser(UUID.randomUUID(), "reset-sub", tenant.getId(), "reset@example.com",
				"Marcus Vance", UserRole.TENANT_ADMIN, UserStatus.ACTIVE, Instant.now()));

		send("/api/v1/password-resets", "{\"email\":\"Reset@example.com\"}").andExpect(status().isAccepted());
		ArgumentCaptor<String> link = ArgumentCaptor.forClass(String.class);
		verify(this.sender).send(eq("reset@example.com"), any(), link.capture());
		String token = link.getValue().substring(link.getValue().indexOf("reset=") + 6);
		String body = "{\"token\":\"" + token + "\",\"password\":\"A-new-Passw0rd!\"}";

		send("/api/v1/password-resets/confirm", body).andExpect(status().isNoContent());
		verify(this.identity).setPassword("reset-sub", "A-new-Passw0rd!");
		send("/api/v1/password-resets/confirm", body).andExpect(status().isBadRequest());
	}

	private ResultActions send(String path, String json) throws Exception {
		return this.mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(json));
	}

}
