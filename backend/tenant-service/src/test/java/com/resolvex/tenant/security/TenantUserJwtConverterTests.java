package com.resolvex.tenant.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import com.resolvex.tenant.tenant.Tenant;
import com.resolvex.tenant.tenant.TenantRepository;
import com.resolvex.tenant.tenant.TenantStatus;
import com.resolvex.tenant.user.TenantUser;
import com.resolvex.tenant.user.TenantUserRepository;
import com.resolvex.tenant.user.UserRole;
import com.resolvex.tenant.user.UserStatus;

class TenantUserJwtConverterTests {

	private final TenantUserRepository users = mock(TenantUserRepository.class);

	private final TenantRepository tenants = mock(TenantRepository.class);

	private final TenantUserJwtConverter converter = new TenantUserJwtConverter(this.users, this.tenants);

	private final UUID tenantId = UUID.randomUUID();

	@Test
	void anUnknownSubjectIsSignedInButNotRegistered() {
		when(this.users.findByAsgardeoSub("sub-1")).thenReturn(Optional.empty());

		TenantAuthenticationToken authentication = convert(jwt("sub-1").claim("email", "new@example.com").build());

		assertThat(authentication.getPrincipal().registered()).isFalse();
		assertThat(authentication.getPrincipal().email()).isEqualTo("new@example.com");
		assertThat(authentication.getAuthorities()).isEmpty();
		assertThat(authentication.isAuthenticated()).isTrue();
	}

	@Test
	void anActiveUserOfAnActiveTenantGetsTheirRoleFromOurDatabase() {
		givenUser(UserStatus.ACTIVE, TenantStatus.ACTIVE);

		TenantAuthenticationToken authentication = convert(jwt("sub-1").build());

		assertThat(authentication.getPrincipal().tenantId()).isEqualTo(this.tenantId);
		assertThat(authorities(authentication)).containsExactly("ROLE_TENANT_ADMIN");
	}

	@Test
	void aTenantIdClaimInTheTokenIsIgnored() {
		givenUser(UserStatus.ACTIVE, TenantStatus.ACTIVE);
		UUID someoneElsesTenant = UUID.randomUUID();

		TenantAuthenticationToken authentication = convert(
				jwt("sub-1").claim("tenant_id", someoneElsesTenant.toString()).build());

		assertThat(authentication.getPrincipal().tenantId()).isEqualTo(this.tenantId);
	}

	@Test
	void aDisabledUserGetsNoAuthorities() {
		givenUser(UserStatus.DISABLED, TenantStatus.ACTIVE);

		TenantAuthenticationToken authentication = convert(jwt("sub-1").build());

		assertThat(authentication.getPrincipal().registered()).isTrue();
		assertThat(authentication.getPrincipal().enabled()).isFalse();
		assertThat(authentication.getAuthorities()).isEmpty();
	}

	@Test
	void aSuspendedTenantGetsNoAuthorities() {
		givenUser(UserStatus.ACTIVE, TenantStatus.SUSPENDED);

		TenantAuthenticationToken authentication = convert(jwt("sub-1").build());

		assertThat(authentication.getPrincipal().tenantStatus()).isEqualTo(TenantStatus.SUSPENDED);
		assertThat(authentication.getAuthorities()).isEmpty();
	}

	@Test
	void aPendingTenantGetsNoAuthorities() {
		givenUser(UserStatus.ACTIVE, TenantStatus.PENDING);

		TenantAuthenticationToken authentication = convert(jwt("sub-1").build());

		assertThat(authentication.getAuthorities()).isEmpty();
	}

	private void givenUser(UserStatus userStatus, TenantStatus tenantStatus) {
		when(this.users.findByAsgardeoSub("sub-1")).thenReturn(Optional.of(new TenantUser(UUID.randomUUID(), "sub-1",
				this.tenantId, "owner@example.com", "Marcus Vance", UserRole.TENANT_ADMIN, userStatus, Instant.now())));
		when(this.tenants.findById(this.tenantId))
			.thenReturn(Optional.of(new Tenant(this.tenantId, "Spice Garden", tenantStatus, Instant.now())));
	}

	private TenantAuthenticationToken convert(Jwt jwt) {
		return (TenantAuthenticationToken) this.converter.convert(jwt);
	}

	private static Jwt.Builder jwt(String subject) {
		return Jwt.withTokenValue("token").header("alg", "RS256").subject(subject);
	}

	private static java.util.List<String> authorities(TenantAuthenticationToken authentication) {
		return authentication.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();
	}

}
