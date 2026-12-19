package com.resolvex.tenant.registration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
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

import com.resolvex.tenant.identity.IdentityProviderUnavailableException;
import com.resolvex.tenant.identity.IdentityRejectedException;
import com.resolvex.tenant.identity.IdentityUserAlreadyExistsException;
import com.resolvex.tenant.identity.IdentityUserClient;
import com.resolvex.tenant.identity.NewIdentityUser;
import com.resolvex.tenant.tenant.Tenant;
import com.resolvex.tenant.tenant.TenantRepository;
import com.resolvex.tenant.tenant.TenantStatus;
import com.resolvex.tenant.user.TenantUser;
import com.resolvex.tenant.user.TenantUserRepository;
import com.resolvex.tenant.user.UserRole;
import com.resolvex.tenant.user.UserStatus;

/**
 * The registration endpoint with the real security setup and the real database. Only Asgardeo is
 * replaced by a mock. These tests commit real rows, so every test cleans up the rows it created
 * (all test emails end with {@code @registration-test.example}).
 */
@SpringBootTest
@AutoConfigureMockMvc
class TenantRegistrationTests {

	private static final String DOMAIN = "@registration-test.example";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TenantRepository tenants;

	@Autowired
	private TenantUserRepository users;

	@MockitoBean
	private IdentityUserClient identity;

	@AfterEach
	void removeRowsCreatedByTheTest() {
		List<TenantUser> created = this.users.findAll().stream().filter((user) -> user.getEmail().endsWith(DOMAIN)).toList();
		this.users.deleteAll(created);
		this.users.flush();
		created.forEach((user) -> this.tenants.deleteById(user.getTenantId()));
	}

	@Test
	void registersATenantAndItsAdminWithoutBeingSignedIn() throws Exception {
		when(this.identity.createUser(any())).thenReturn("idp-user-1");

		ResultActions result = register(body("Spice Garden  Holdings", "Marcus  Vance", "+94 77 123 4567",
				"Marcus" + DOMAIN, "Str0ngPass", true));

		result.andExpect(status().isCreated())
			.andExpect(jsonPath("$.tenantId").exists())
			.andExpect(jsonPath("$.email").value("marcus" + DOMAIN))
			.andExpect(content().string(not(containsString("Str0ngPass"))));

		TenantUser admin = this.users.findByAsgardeoSub("idp-user-1").orElseThrow();
		assertThat(admin.getEmail()).isEqualTo("marcus" + DOMAIN);
		assertThat(admin.getFullName()).isEqualTo("Marcus Vance");
		assertThat(admin.getPhone()).isEqualTo("+94771234567");
		assertThat(admin.getRole()).isEqualTo(UserRole.TENANT_ADMIN);
		assertThat(admin.getStatus()).isEqualTo(UserStatus.ACTIVE);
		Tenant tenant = this.tenants.findById(admin.getTenantId()).orElseThrow();
		assertThat(tenant.getCompanyName()).isEqualTo("Spice Garden Holdings");
		assertThat(tenant.getStatus()).isEqualTo(TenantStatus.PENDING);
		assertThat(tenant.getTermsAcceptedAt()).isNotNull();

		ArgumentCaptor<NewIdentityUser> sent = ArgumentCaptor.forClass(NewIdentityUser.class);
		verify(this.identity).createUser(sent.capture());
		assertThat(sent.getValue().email()).isEqualTo("marcus" + DOMAIN);
		assertThat(sent.getValue().givenName()).isEqualTo("Marcus");
		assertThat(sent.getValue().familyName()).isEqualTo("Vance");
		assertThat(sent.getValue().tenantId()).isEqualTo(tenant.getId());
	}

	@Test
	void theSameEmailCannotRegisterTwiceEvenInADifferentCase() throws Exception {
		when(this.identity.createUser(any())).thenReturn("idp-user-1");
		register(body("Spice Garden", "Marcus Vance", "+94771234567", "dupe" + DOMAIN, "Str0ngPass", true))
			.andExpect(status().isCreated());

		register(body("Another Company", "Someone Else", "+94771234568", "DUPE" + DOMAIN, "Str0ngPass", true))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.status").value(409))
			.andExpect(jsonPath("$.errors.email").value("An account with this email already exists."));

		verify(this.identity).createUser(any());
	}

	@Test
	void anEmailThatAsgardeoAlreadyHasIsAConflictAndSavesNothing() throws Exception {
		when(this.identity.createUser(any())).thenThrow(new IdentityUserAlreadyExistsException());

		register(body("Spice Garden", "Marcus Vance", "+94771234567", "idp-has-it" + DOMAIN, "Str0ngPass", true))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.errors.email").exists());

		assertThat(this.users.existsByEmailIgnoreCase("idp-has-it" + DOMAIN)).isFalse();
	}

	@Test
	void aPasswordAsgardeoRefusesComesBackAsAPasswordError() throws Exception {
		when(this.identity.createUser(any())).thenThrow(new IdentityRejectedException("Password pattern policy violated"));

		register(body("Spice Garden", "Marcus Vance", "+94771234567", "weak" + DOMAIN, "Str0ngPass", true))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.password").exists());

		assertThat(this.users.existsByEmailIgnoreCase("weak" + DOMAIN)).isFalse();
	}

	@Test
	void whenAsgardeoIsDownTheAnswerIs503AndNothingIsSaved() throws Exception {
		when(this.identity.createUser(any())).thenThrow(new IdentityProviderUnavailableException("down"));

		register(body("Spice Garden", "Marcus Vance", "+94771234567", "down" + DOMAIN, "Str0ngPass", true))
			.andExpect(status().isServiceUnavailable())
			.andExpect(jsonPath("$.status").value(503))
			.andExpect(content().string(not(containsString("down\""))));

		assertThat(this.users.existsByEmailIgnoreCase("down" + DOMAIN)).isFalse();
	}

	@Test
	void ifTheDatabaseStepFailsTheAsgardeoUserIsRemovedAgain() throws Exception {
		// Someone else already holds this Asgardeo user id, so saving our record fails.
		Tenant other = this.tenants.saveAndFlush(
				new Tenant(UUID.randomUUID(), "Other Chain", TenantStatus.ACTIVE, Instant.now()));
		this.users.saveAndFlush(new TenantUser(UUID.randomUUID(), "taken-sub", other.getId(), "other" + DOMAIN,
				"Other Person", UserRole.TENANT_ADMIN, UserStatus.ACTIVE, Instant.now()));
		when(this.identity.createUser(any())).thenReturn("taken-sub");

		register(body("Spice Garden", "Marcus Vance", "+94771234567", "undo" + DOMAIN, "Str0ngPass", true))
			.andExpect(status().isConflict());

		verify(this.identity).deleteUser("taken-sub");
		assertThat(this.users.existsByEmailIgnoreCase("undo" + DOMAIN)).isFalse();
		assertThat(this.tenants.findAll().stream().filter((t) -> t.getCompanyName().equals("Spice Garden")))
			.as("no half-registered tenant is left behind")
			.isEmpty();
	}

	@Test
	void everyFieldIsValidatedOnTheServerAndNothingIsSentToAsgardeo() throws Exception {
		register(body("A", "B", "12", "not-an-email", "short", false))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.status").value(400))
			.andExpect(jsonPath("$.message").value("Validation failed"))
			.andExpect(jsonPath("$.errors.companyName").exists())
			.andExpect(jsonPath("$.errors.adminName").exists())
			.andExpect(jsonPath("$.errors.phone").exists())
			.andExpect(jsonPath("$.errors.email").exists())
			.andExpect(jsonPath("$.errors.password").exists())
			.andExpect(jsonPath("$.errors.acceptTerms").exists());

		verifyNoInteractions(this.identity);
	}

	@Test
	void aMissingBodyFieldIsAValidationErrorToo() throws Exception {
		register("{}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.companyName").exists())
			.andExpect(jsonPath("$.errors.acceptTerms").exists());

		verify(this.identity, never()).createUser(any());
		verify(this.identity, never()).deleteUser(anyString());
	}

	@Test
	void aPasswordWithoutAnUppercaseLetterIsRefused() throws Exception {
		register(body("Spice Garden", "Marcus Vance", "+94771234567", "case" + DOMAIN, "alllowercase1", true))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.password").value("Use a lowercase letter, an uppercase letter and a number"));

		verifyNoInteractions(this.identity);
	}

	private ResultActions register(String json) throws Exception {
		return this.mockMvc.perform(post("/api/v1/tenants/register").contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private static String body(String company, String admin, String phone, String email, String password,
			boolean acceptTerms) {
		return """
				{"companyName":"%s","adminName":"%s","phone":"%s","email":"%s","password":"%s","acceptTerms":%s}
				""".formatted(company, admin, phone, email, password, acceptTerms);
	}

}
