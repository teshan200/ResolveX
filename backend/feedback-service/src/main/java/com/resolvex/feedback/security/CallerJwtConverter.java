package com.resolvex.feedback.security;

import java.util.List;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import com.resolvex.feedback.identity.Caller;
import com.resolvex.feedback.identity.TenantServiceClient;

/**
 * Turns a verified token into our view of the caller. The token only proves who the person is. Their tenant and
 * role come from tenant-service, never from the token or the request. Only an active tenant administrator of an
 * active (email-verified) tenant gets a role, so everyone else is refused with 403.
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
		List<SimpleGrantedAuthority> authorities = caller.isTenantAdmin()
				? List.of(new SimpleGrantedAuthority("ROLE_TENANT_ADMIN"))
				: caller.isBranchManager() ? List.of(new SimpleGrantedAuthority("ROLE_BRANCH_MANAGER")) : List.of();
		return new FeedbackAuthenticationToken(jwt, caller, authorities);
	}

}
