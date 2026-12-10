package com.resolvex.tenant.invitation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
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
 * Employee accounts and invitations with the real security setup and the real database. Only Asgardeo, the token
 * check and the invitation sender are replaced. The tests commit real rows, so every test removes the rows it made
 * (all test emails end with {@code @account-test.example}).
 */
@SpringBootTest
@AutoConfigureMockMvc
class EmployeeAccountTests {

	private static final String DOMAIN = "@account-test.example";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TenantRepository tenants;

	@Autowired
	private TenantUserRepository users;

	@Autowired
	private UserInvitationRepository invitationRows;

	@MockitoBean
	private JwtDecoder jwtDecoder;

	@MockitoBean
	private IdentityUserClient identity;

	@MockitoBean
	private InvitationSender sender;

	private UUID tenantId;

	private UUID otherTenantId;

	@BeforeEach
	void givenTwoCompaniesWithAnAdministratorEach() {
		this.tenantId = givenTenant("Spice Garden", "owner-sub", "owner" + DOMAIN, UserRole.TENANT_ADMIN);
		this.otherTenantId = givenTenant("Lotus Tea", "other-sub", "other" + DOMAIN, UserRole.TENANT_ADMIN);
		givenToken("owner-tok", "owner-sub", "owner" + DOMAIN);
		givenToken("other-tok", "other-sub", "other" + DOMAIN);
	}

	@AfterEach
	void removeRowsCreatedByTheTest() {
		List<TenantUser> created = this.users.findAll().stream().filter((user) -> user.getEmail().endsWith(DOMAIN)).toList();
		this.users.deleteAll(created);
		this.users.flush();
		this.tenants.deleteById(this.tenantId);
		this.tenants.deleteById(this.otherTenantId);
	}

	@Test
	void addingAnEmployeeCreatesTheirAccountAndInvitesThem() throws Exception {
		when(this.identity.createUser(any())).thenReturn("emp-sub-1");
		UUID employeeId = UUID.randomUUID();

		save("owner-tok", employeeId, "Nimal Silva", "Nimal" + DOMAIN, "STAFF").andExpect(status().isOk())
			.andExpect(jsonPath("$.invited").value(true));

		ArgumentCaptor<NewIdentityUser> created = ArgumentCaptor.forClass(NewIdentityUser.class);
		verify(this.identity).createUser(created.capture());
		assertThat(created.getValue().email()).isEqualTo("nimal" + DOMAIN);
		assertThat(created.getValue().tenantId()).isEqualTo(this.tenantId);
		// A long random placeholder: nobody is told it, the employee replaces it through the invitation.
		assertThat(created.getValue().password()).hasSizeGreaterThanOrEqualTo(24);

		TenantUser account = this.users.findByEmployeeId(employeeId).orElseThrow();
		assertThat(account.getTenantId()).isEqualTo(this.tenantId);
		assertThat(account.getRole()).isEqualTo(UserRole.STAFF);
		assertThat(account.getStatus()).isEqualTo(UserStatus.ACTIVE);
		assertThat(account.getEmailVerifiedAt()).isNull();
		assertThat(this.invitationRows.countByUserId(account.getId())).isEqualTo(1);

		ArgumentCaptor<String> link = ArgumentCaptor.forClass(String.class);
		verify(this.sender).send(eq("nimal" + DOMAIN), eq("Nimal Silva"), eq("Spice Garden"), link.capture(),
				any(Duration.class));
		assertThat(link.getValue()).contains("/reset-password?token=");
	}

	@Test
	void aBranchManagerGetsTheBranchManagerRole() throws Exception {
		when(this.identity.createUser(any())).thenReturn("emp-sub-2");
		UUID employeeId = UUID.randomUUID();

		save("owner-tok", employeeId, "Kamal Perera", "Kamal" + DOMAIN, "BRANCH_MANAGER").andExpect(status().isOk());

		assertThat(this.users.findByEmployeeId(employeeId).orElseThrow().getRole()).isEqualTo(UserRole.BRANCH_MANAGER);
	}

	@Test
	void anAdministratorRoleCannotBeGivenThisWay() throws Exception {
		save("owner-tok", UUID.randomUUID(), "Sneaky", "sneaky" + DOMAIN, "TENANT_ADMIN").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.role").exists());

		verify(this.identity, never()).createUser(any());
	}

	@Test
	void badDetailsAreRefusedWithFieldMessages() throws Exception {
		save("owner-tok", UUID.randomUUID(), " ", "not-an-email", "STAFF").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.name").exists())
			.andExpect(jsonPath("$.errors.email").exists());
	}

	@Test
	void anEmailThatAlreadyHasAnAccountIsRefusedWithoutCallingAsgardeo() throws Exception {
		save("owner-tok", UUID.randomUUID(), "Owner Again", "owner" + DOMAIN, "STAFF").andExpect(status().isConflict())
			.andExpect(jsonPath("$.errors.email").exists());

		verify(this.identity, never()).createUser(any());
	}

	@Test
	void anEmailAsgardeoAlreadyHasIsAConflictOnTheEmailField() throws Exception {
		when(this.identity.createUser(any())).thenThrow(new IdentityUserAlreadyExistsException());

		save("owner-tok", UUID.randomUUID(), "Nimal Silva", "nimal" + DOMAIN, "STAFF").andExpect(status().isConflict())
			.andExpect(jsonPath("$.errors.email").exists());
	}

	@Test
	void whenAsgardeoIsDownNothingIsSavedAndTheAnswerIs503() throws Exception {
		when(this.identity.createUser(any())).thenThrow(new IdentityProviderUnavailableException("down"));
		UUID employeeId = UUID.randomUUID();

		save("owner-tok", employeeId, "Nimal Silva", "nimal" + DOMAIN, "STAFF").andExpect(status().isServiceUnavailable());

		assertThat(this.users.findByEmployeeId(employeeId)).isEmpty();
	}

	@Test
	void changingTheRoleOrNameKeepsTheAccountAndSendsNoNewInvitation() throws Exception {
		when(this.identity.createUser(any())).thenReturn("emp-sub-3");
		UUID employeeId = UUID.randomUUID();
		save("owner-tok", employeeId, "Nimal Silva", "nimal" + DOMAIN, "STAFF").andExpect(status().isOk());

		save("owner-tok", employeeId, "Nimal S. Silva", "nimal" + DOMAIN, "BRANCH_MANAGER").andExpect(status().isOk())
			.andExpect(jsonPath("$.invited").value(false));

		TenantUser account = this.users.findByEmployeeId(employeeId).orElseThrow();
		assertThat(account.getRole()).isEqualTo(UserRole.BRANCH_MANAGER);
		assertThat(account.getFullName()).isEqualTo("Nimal S. Silva");
		verify(this.identity).createUser(any());
	}

	@Test
	void changingTheEmailMakesANewLoginAndInvitesAgain() throws Exception {
		when(this.identity.createUser(any())).thenReturn("emp-sub-old", "emp-sub-new");
		UUID employeeId = UUID.randomUUID();
		save("owner-tok", employeeId, "Nimal Silva", "nimal" + DOMAIN, "STAFF").andExpect(status().isOk());

		save("owner-tok", employeeId, "Nimal Silva", "nimal.new" + DOMAIN, "STAFF").andExpect(status().isOk())
			.andExpect(jsonPath("$.invited").value(true));

		TenantUser account = this.users.findByEmployeeId(employeeId).orElseThrow();
		assertThat(account.getEmail()).isEqualTo("nimal.new" + DOMAIN);
		assertThat(account.getAsgardeoSub()).isEqualTo("emp-sub-new");
		verify(this.identity).deleteUser("emp-sub-old");
		assertThat(this.invitationRows.countByUserId(account.getId())).isEqualTo(1);
	}

	@Test
	void removingDeletesTheAccountAtAsgardeoAndHere() throws Exception {
		when(this.identity.createUser(any())).thenReturn("emp-sub-4");
		UUID employeeId = UUID.randomUUID();
		save("owner-tok", employeeId, "Nimal Silva", "nimal" + DOMAIN, "STAFF").andExpect(status().isOk());

		this.mockMvc.perform(delete("/api/v1/employee-accounts/" + employeeId).header("Authorization", "Bearer owner-tok"))
			.andExpect(status().isNoContent());

		verify(this.identity).deleteUser("emp-sub-4");
		assertThat(this.users.findByEmployeeId(employeeId)).isEmpty();
	}

	@Test
	void removingAnEmployeeWithoutAnAccountIsNotAnError() throws Exception {
		this.mockMvc.perform(delete("/api/v1/employee-accounts/" + UUID.randomUUID()).header("Authorization", "Bearer owner-tok"))
			.andExpect(status().isNoContent());

		verify(this.identity, never()).deleteUser(anyString());
	}

	@Test
	void anotherCompanysAdministratorCannotTouchTheAccount() throws Exception {
		when(this.identity.createUser(any())).thenReturn("emp-sub-5");
		UUID employeeId = UUID.randomUUID();
		save("owner-tok", employeeId, "Nimal Silva", "nimal" + DOMAIN, "STAFF").andExpect(status().isOk());

		save("other-tok", employeeId, "Nimal Silva", "nimal" + DOMAIN, "BRANCH_MANAGER").andExpect(status().isNotFound());
		this.mockMvc.perform(delete("/api/v1/employee-accounts/" + employeeId).header("Authorization", "Bearer other-tok"))
			.andExpect(status().isNoContent());

		verify(this.identity, never()).deleteUser(anyString());
		assertThat(this.users.findByEmployeeId(employeeId).orElseThrow().getRole()).isEqualTo(UserRole.STAFF);
	}

	@Test
	void onlyTenantAdministratorsMayUseIt() throws Exception {
		UUID staffTenant = givenTenant("Staff Co", "staff-sub", "staff" + DOMAIN, UserRole.STAFF);
		givenToken("staff-tok", "staff-sub", "staff" + DOMAIN);
		try {
			save("staff-tok", UUID.randomUUID(), "Nimal Silva", "nimal" + DOMAIN, "STAFF").andExpect(status().isForbidden());
			this.mockMvc.perform(put("/api/v1/employee-accounts/" + UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON)
				.content("{}")).andExpect(status().isUnauthorized());
		}
		finally {
			this.users.findAll().stream().filter((user) -> user.getTenantId().equals(staffTenant)).forEach(this.users::delete);
			this.users.flush();
			this.tenants.deleteById(staffTenant);
		}
	}

	@Test
	void aBranchManagerCanAddStaffToTheirOwnCompany() throws Exception {
		givenBranchManager();
		when(this.identity.createUser(any())).thenReturn("emp-sub-bm-1");
		UUID employeeId = UUID.randomUUID();

		save("manager-tok", employeeId, "Nimal Silva", "nimal" + DOMAIN, "STAFF").andExpect(status().isOk())
			.andExpect(jsonPath("$.invited").value(true));

		TenantUser account = this.users.findByEmployeeId(employeeId).orElseThrow();
		assertThat(account.getTenantId()).isEqualTo(this.tenantId);
		assertThat(account.getRole()).isEqualTo(UserRole.STAFF);
	}

	@Test
	void aBranchManagerCannotAddAManagerOrAnAdministrator() throws Exception {
		givenBranchManager();

		save("manager-tok", UUID.randomUUID(), "Nimal Silva", "nimal" + DOMAIN, "BRANCH_MANAGER")
			.andExpect(status().isForbidden());
		save("manager-tok", UUID.randomUUID(), "Nimal Silva", "nimal" + DOMAIN, "TENANT_ADMIN")
			.andExpect(status().isBadRequest());

		verify(this.identity, never()).createUser(any());
	}

	@Test
	void aBranchManagerCannotChangeRemoveOrReinviteAnAccount() throws Exception {
		givenBranchManager();
		when(this.identity.createUser(any())).thenReturn("emp-sub-bm-2");
		UUID employeeId = UUID.randomUUID();
		save("owner-tok", employeeId, "Nimal Silva", "nimal" + DOMAIN, "STAFF").andExpect(status().isOk());

		save("manager-tok", employeeId, "Taken Over", "attacker" + DOMAIN, "STAFF").andExpect(status().isForbidden());
		this.mockMvc.perform(delete("/api/v1/employee-accounts/" + employeeId).header("Authorization", "Bearer manager-tok"))
			.andExpect(status().isForbidden());
		this.mockMvc.perform(post("/api/v1/employee-accounts/" + employeeId + "/invitation")
			.header("Authorization", "Bearer manager-tok")).andExpect(status().isForbidden());

		assertThat(this.users.findByEmployeeId(employeeId).orElseThrow().getEmail()).isEqualTo("nimal" + DOMAIN);
		verify(this.identity, never()).deleteUser(anyString());
	}

	@Test
	void theInvitationCanBeSentAgainUntilThePasswordIsChosen() throws Exception {
		when(this.identity.createUser(any())).thenReturn("emp-sub-6");
		UUID employeeId = UUID.randomUUID();
		save("owner-tok", employeeId, "Nimal Silva", "nimal" + DOMAIN, "STAFF").andExpect(status().isOk());

		this.mockMvc.perform(post("/api/v1/employee-accounts/" + employeeId + "/invitation")
			.header("Authorization", "Bearer owner-tok")).andExpect(status().isAccepted());

		TenantUser account = this.users.findByEmployeeId(employeeId).orElseThrow();
		// The first link is replaced, not added to.
		assertThat(this.invitationRows.countByUserId(account.getId())).isEqualTo(1);
	}

	@Test
	void choosingAPasswordWithTheLinkSetsItAtAsgardeoAndUsesUpTheLink() throws Exception {
		when(this.identity.createUser(any())).thenReturn("emp-sub-7");
		UUID employeeId = UUID.randomUUID();
		save("owner-tok", employeeId, "Nimal Silva", "nimal" + DOMAIN, "STAFF").andExpect(status().isOk());
		String token = tokenFromLink();

		accept(token, "N3wStr0ngPass!").andExpect(status().isOk()).andExpect(jsonPath("$.email").value("nimal" + DOMAIN));

		verify(this.identity).setPassword("emp-sub-7", "N3wStr0ngPass!");
		assertThat(this.users.findByEmployeeId(employeeId).orElseThrow().getEmailVerifiedAt()).isNotNull();
		// A link works once.
		accept(token, "An0therPass!").andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.token").exists());
	}

	@Test
	void aPasswordAsgardeoRefusesKeepsTheLinkUsable() throws Exception {
		when(this.identity.createUser(any())).thenReturn("emp-sub-8");
		save("owner-tok", UUID.randomUUID(), "Nimal Silva", "nimal" + DOMAIN, "STAFF").andExpect(status().isOk());
		String token = tokenFromLink();
		org.mockito.Mockito.doThrow(new IdentityRejectedException("Password pattern policy violated"))
			.when(this.identity)
			.setPassword(anyString(), eq("weak"));

		accept(token, "weak").andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.password").exists());
		accept(token, "N3wStr0ngPass!").andExpect(status().isOk());
	}

	@Test
	void aMadeUpLinkIsRefused() throws Exception {
		accept("not-a-real-token", "N3wStr0ngPass!").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.token").exists());

		verify(this.identity, never()).setPassword(anyString(), anyString());
	}

	@Test
	void anExpiredLinkIsRefused() throws Exception {
		when(this.identity.createUser(any())).thenReturn("emp-sub-9");
		UUID employeeId = UUID.randomUUID();
		save("owner-tok", employeeId, "Nimal Silva", "nimal" + DOMAIN, "STAFF").andExpect(status().isOk());
		String token = tokenFromLink();
		TenantUser account = this.users.findByEmployeeId(employeeId).orElseThrow();
		UserInvitation invitation = this.invitationRows.findAll().stream()
			.filter((row) -> row.getUserId().equals(account.getId()))
			.findFirst()
			.orElseThrow();
		this.invitationRows.delete(invitation);
		this.invitationRows.saveAndFlush(new UserInvitation(UUID.randomUUID(), account.getId(), invitation.getTokenHash(),
				Instant.now().minus(Duration.ofDays(8)), Instant.now().minus(Duration.ofDays(1))));

		accept(token, "N3wStr0ngPass!").andExpect(status().isBadRequest());
	}

	/** A branch manager of the first company; removed with the other test accounts after the test. */
	private void givenBranchManager() {
		this.users.saveAndFlush(new TenantUser(UUID.randomUUID(), "manager-sub", this.tenantId, "manager" + DOMAIN,
				"Test Manager", UserRole.BRANCH_MANAGER, UserStatus.ACTIVE, Instant.now()));
		givenToken("manager-tok", "manager-sub", "manager" + DOMAIN);
	}

	private ResultActions save(String token, UUID employeeId, String name, String email, String role) throws Exception {
		return this.mockMvc.perform(put("/api/v1/employee-accounts/" + employeeId).header("Authorization", "Bearer " + token)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"" + name + "\",\"email\":\"" + email + "\",\"role\":\"" + role + "\"}"));
	}

	private ResultActions accept(String token, String password) throws Exception {
		return this.mockMvc.perform(post("/api/v1/invitations/accept").contentType(MediaType.APPLICATION_JSON)
			.content("{\"token\":\"" + token + "\",\"password\":\"" + password + "\"}"));
	}

	private String tokenFromLink() {
		ArgumentCaptor<String> link = ArgumentCaptor.forClass(String.class);
		verify(this.sender, org.mockito.Mockito.atLeastOnce()).send(anyString(), anyString(), anyString(), link.capture(),
				any(Duration.class));
		String last = link.getAllValues().get(link.getAllValues().size() - 1);
		return last.substring(last.indexOf("token=") + "token=".length());
	}

	private UUID givenTenant(String company, String sub, String email, UserRole role) {
		Tenant tenant = this.tenants.saveAndFlush(new Tenant(UUID.randomUUID(), company, TenantStatus.ACTIVE, Instant.now()));
		this.users.saveAndFlush(new TenantUser(UUID.randomUUID(), sub, tenant.getId(), email, "Test " + role, role,
				UserStatus.ACTIVE, Instant.now()));
		return tenant.getId();
	}

	private void givenToken(String tokenValue, String subject, String email) {
		Jwt jwt = Jwt.withTokenValue(tokenValue).header("alg", "RS256").subject(subject).claim("email", email).build();
		when(this.jwtDecoder.decode(tokenValue)).thenReturn(jwt);
	}

}
