package com.resolvex.tenant.security;

import java.util.Collection;

import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/** A verified Asgardeo token together with the {@link CurrentUser} we resolved from it. */
public class TenantAuthenticationToken extends AbstractAuthenticationToken {

	private final Jwt jwt;

	private final CurrentUser currentUser;

	public TenantAuthenticationToken(Jwt jwt, CurrentUser currentUser,
			Collection<? extends GrantedAuthority> authorities) {
		super(authorities);
		this.jwt = jwt;
		this.currentUser = currentUser;
		setAuthenticated(true);
	}

	@Override
	public Object getCredentials() {
		return this.jwt;
	}

	@Override
	public CurrentUser getPrincipal() {
		return this.currentUser;
	}

	@Override
	public String getName() {
		return this.currentUser.subject();
	}

}
