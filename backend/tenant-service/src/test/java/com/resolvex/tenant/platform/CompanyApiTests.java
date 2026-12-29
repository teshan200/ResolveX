package com.resolvex.tenant.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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

/** Runs against the real database, which may hold other companies, so every check searches a unique name. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CompanyApiTests {

	private static final String URL = "/api/v1/platform/companies";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TenantRepository tenants;

	@Autowired
	private TenantUserRepository users;

	@MockitoBean
	private JwtDecoder jwtDecoder;

	@Autowired
	private AuditEntryRepository audit;

	@Autowired
	private jakarta.persistence.EntityManager entityManager;

	@MockitoBean
	private SuspensionNoticeSender notices;

	private final String marker = "zz" + UUID.randomUUID().toString().substring(0, 8);

	private Tenant platform;

	@BeforeEach
	void aSuperAdmin() {
		this.platform = this.tenants.findByPlatformTrue()
			.orElseGet(() -> this.tenants.saveAndFlush(Tenant.platform(UUID.randomUUID(), "ResolveX", Instant.now())));
		person(this.platform, "root", UserRole.SUPER_ADMIN);
	}

	@Test
	void listsACompanyWithItsAdministratorAndUserCount() throws Exception {
		Tenant company = company("Spice " + this.marker, TenantStatus.ACTIVE);
		person(company, "owner", UserRole.TENANT_ADMIN);
		person(company, "cook", UserRole.STAFF);

		search("root", this.marker).andExpect(status().isOk())
			.andExpect(jsonPath("$.total").value(1))
			.andExpect(jsonPath("$.companies[0].status").value("ACTIVE"))
			.andExpect(jsonPath("$.companies[0].users").value(2))
			.andExpect(jsonPath("$.companies[0].admin.email").value(email("owner")))
			.andExpect(jsonPath("$.companies[0].subscription").doesNotExist());
	}

	@Test
	void filtersByStatusAndHidesDeletedAndPlatformCompanies() throws Exception {
		company("Open " + this.marker, TenantStatus.ACTIVE);
		company("Held " + this.marker, TenantStatus.SUSPENDED);
		Tenant gone = company("Gone " + this.marker, TenantStatus.DELETED);

		search("root", this.marker).andExpect(jsonPath("$.total").value(2));
		this.mockMvc
			.perform(get(URL).param("search", this.marker).param("status", "SUSPENDED")
				.header("Authorization", "Bearer root"))
			.andExpect(jsonPath("$.total").value(1))
			.andExpect(jsonPath("$.companies[0].name").value("Held " + this.marker));
		open("root", gone.getId()).andExpect(status().isNotFound());
		open("root", this.platform.getId()).andExpect(status().isNotFound());
	}

	@Test
	void onlySuperAdminsMayLook() throws Exception {
		Tenant company = company("Spice " + this.marker, TenantStatus.ACTIVE);
		person(company, "owner", UserRole.TENANT_ADMIN);

		search("owner", this.marker).andExpect(status().isForbidden());
		open("owner", company.getId()).andExpect(status().isForbidden());
		this.mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
	}

	@Test
	void suspendingLocksTheCompanyOutUntilItIsReactivatedAndBothAreRecorded() throws Exception {
		Tenant company = company("Spice " + this.marker, TenantStatus.ACTIVE);
		person(company, "owner", UserRole.TENANT_ADMIN);

		act("root", company.getId(), "suspend", "{\"reason\":\"Security concern\",\"notifyAdmins\":true}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("SUSPENDED"));
		verify(this.notices).send(eq(email("owner")), any(), eq(company.getCompanyName()), eq("Security concern"));
		this.mockMvc.perform(get("/api/v1/subscription").header("Authorization", "Bearer owner"))
			.andExpect(status().isForbidden());

		act("root", company.getId(), "reactivate", "{\"reason\":\"Resolved\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("ACTIVE"));
		this.mockMvc.perform(get("/api/v1/subscription").header("Authorization", "Bearer owner"))
			.andExpect(status().isOk());

		assertThat(this.audit.findByTargetTenantIdOrderByCreatedAt(company.getId()))
			.extracting(AuditEntry::getAction, AuditEntry::getReason, AuditEntry::getActorEmail)
			.containsExactly(org.assertj.core.api.Assertions.tuple(AuditAction.SUSPEND, "Security concern", email("root")),
					org.assertj.core.api.Assertions.tuple(AuditAction.REACTIVATE, "Resolved", email("root")));
	}

	@Test
	void aFailedNoticeDoesNotUndoTheSuspensionAndNoneIsSentUnlessAsked() throws Exception {
		Tenant first = company("First " + this.marker, TenantStatus.ACTIVE);
		person(first, "owner", UserRole.TENANT_ADMIN);
		doThrow(new IllegalStateException("mail is down")).when(this.notices).send(any(), any(), any(), any());

		act("root", first.getId(), "suspend", "{\"reason\":\"x\",\"notifyAdmins\":true}").andExpect(status().isOk());

		Tenant second = company("Second " + this.marker, TenantStatus.ACTIVE);
		person(second, "chef", UserRole.TENANT_ADMIN);
		act("root", second.getId(), "suspend", "{\"reason\":\"x\",\"notifyAdmins\":false}").andExpect(status().isOk());
		verify(this.notices, never()).send(eq(email("chef")), any(), any(), any());
	}

	@Test
	void refusesTheWrongStateAMissingReasonTheWrongCallerAndThePlatform() throws Exception {
		Tenant company = company("Spice " + this.marker, TenantStatus.ACTIVE);
		person(company, "owner", UserRole.TENANT_ADMIN);
		String body = "{\"reason\":\"x\",\"notifyAdmins\":false}";

		act("root", company.getId(), "reactivate", "{\"reason\":\"x\"}").andExpect(status().isConflict());
		act("root", company.getId(), "suspend", "{\"reason\":\"  \"}").andExpect(status().isBadRequest());
		act("owner", company.getId(), "suspend", body).andExpect(status().isForbidden());
		act("root", this.platform.getId(), "suspend", body).andExpect(status().isNotFound());
		assertThat(this.audit.findByTargetTenantIdOrderByCreatedAt(company.getId())).isEmpty();
	}

	@Test
	void deletingHidesTheCompanyLocksItOutAndKeepsItsEmails() throws Exception {
		Tenant company = company("Spice " + this.marker, TenantStatus.ACTIVE);
		person(company, "owner", UserRole.TENANT_ADMIN);

		remove("owner", company.getId(), "Closed").andExpect(status().isForbidden());
		remove("root", this.platform.getId(), "Closed").andExpect(status().isNotFound());
		remove("root", company.getId(), " ").andExpect(status().isBadRequest());
		remove("root", company.getId(), "Closed").andExpect(status().isNoContent());

		open("root", company.getId()).andExpect(status().isNotFound());
		search("root", this.marker).andExpect(jsonPath("$.total").value(0));
		this.mockMvc.perform(get("/api/v1/subscription").header("Authorization", "Bearer owner"))
			.andExpect(status().isForbidden());
		assertThat(this.users.existsByEmailIgnoreCase(email("owner"))).isTrue();
		assertThat(this.audit.findByTargetTenantIdOrderByCreatedAt(company.getId()))
			.extracting(AuditEntry::getAction)
			.containsExactly(AuditAction.DELETE);
	}

	@Test
	void showsWhenSomeoneOfTheCompanyLastUsedTheProduct() throws Exception {
		Tenant company = company("Spice " + this.marker, TenantStatus.ACTIVE);
		person(company, "owner", UserRole.TENANT_ADMIN);
		open("root", company.getId()).andExpect(jsonPath("$.lastActivityAt").isEmpty());

		this.mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer owner")).andExpect(status().isOk());

		this.entityManager.clear();
		open("root", company.getId()).andExpect(jsonPath("$.lastActivityAt").isNotEmpty())
			.andExpect(jsonPath("$.admin.lastSeenAt").isNotEmpty());
	}

	private ResultActions remove(String token, UUID id, String reason) throws Exception {
		return this.mockMvc.perform(delete(URL + "/" + id).header("Authorization", "Bearer " + token)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"reason\":\"" + reason + "\"}"));
	}

	private ResultActions act(String token, UUID id, String action, String body) throws Exception {
		return this.mockMvc.perform(post(URL + "/" + id + "/" + action).header("Authorization", "Bearer " + token)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}

	private Tenant company(String name, TenantStatus state) {
		return this.tenants.saveAndFlush(new Tenant(UUID.randomUUID(), name, state, Instant.now()));
	}

	private String email(String who) {
		return who + "-" + this.marker + "@example.com";
	}

	/** Creates the person and makes the token of the same name sign them in. */
	private void person(Tenant tenant, String who, UserRole role) {
		String subject = who + "-" + this.marker;
		this.users.saveAndFlush(new TenantUser(UUID.randomUUID(), subject, tenant.getId(), email(who), "Test Person",
				role, UserStatus.ACTIVE, Instant.now()));
		when(this.jwtDecoder.decode(who)).thenReturn(Jwt.withTokenValue(who)
			.header("alg", "RS256")
			.subject(subject)
			.issuedAt(Instant.now())
			.expiresAt(Instant.now().plusSeconds(600))
			.build());
	}

	private ResultActions search(String token, String term) throws Exception {
		return this.mockMvc.perform(get(URL).param("search", term).header("Authorization", "Bearer " + token));
	}

	private ResultActions open(String token, UUID id) throws Exception {
		return this.mockMvc.perform(get(URL + "/" + id).header("Authorization", "Bearer " + token));
	}

}
