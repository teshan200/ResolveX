package com.resolvex.org.security;

import java.util.List;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import com.resolvex.org.identity.Caller;
import com.resolvex.org.identity.TenantServiceClient;

/**
 * Turns a verified token into our view of the caller. The token only proves who the person is. Their tenant and
 * role come from tenant-service, never from the token or the request. Only an active super admin, tenant administrator,
 * branch manager or staff member of an active (email-verified) tenant gets a role, so everyone else is refused with 403.
 */
@Component
public class CallerJwtConverter implements Converter<Jwt, AbstractAuthenticationToken> {

	private final TenantServiceClient tenantService;

	public CallerJwtConverter(TenantServiceClient tenantService) {
		this.tenantService = tenantService;
	}

	@Override
	public AbstractAuthenticationToken convert(Jwt jwt) {
		Caller caller = this.tenantService.whoIs(jwt.getSubject(), jwt.getTokenValue());
		List<SimpleGrantedAuthority> authorities = caller.isSuperAdmin()
				? List.of(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"))
				: caller.isTenantAdmin()
				? List.of(new SimpleGrantedAuthority("ROLE_TENANT_ADMIN"))
				: caller.isBranchManager() ? List.of(new SimpleGrantedAuthority("ROLE_BRANCH_MANAGER"))
						: caller.isStaff() ? List.of(new SimpleGrantedAuthority("ROLE_STAFF")) : List.of();
		return new OrgAuthenticationToken(jwt, caller, authorities);
	}

}
