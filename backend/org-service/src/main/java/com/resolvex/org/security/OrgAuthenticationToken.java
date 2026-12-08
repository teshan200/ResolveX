package com.resolvex.org.security;

import java.util.Collection;

import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import com.resolvex.org.identity.Caller;

/** A verified Asgardeo token together with the {@link Caller} that tenant-service resolved from it. */
public class OrgAuthenticationToken extends AbstractAuthenticationToken {

	private final Jwt jwt;

	private final Caller caller;

	public OrgAuthenticationToken(Jwt jwt, Caller caller, Collection<? extends GrantedAuthority> authorities) {
		super(authorities);
		this.jwt = jwt;
		this.caller = caller;
		setAuthenticated(true);
	}

	@Override
	public Object getCredentials() {
		return this.jwt;
	}

	@Override
	public Caller getPrincipal() {
		return this.caller;
	}

	@Override
	public String getName() {
		return this.caller.subject();
	}

}
