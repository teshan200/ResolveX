package com.resolvex.tenant.security;

import java.util.List;
import java.util.Optional;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import com.resolvex.tenant.tenant.Tenant;
import com.resolvex.tenant.tenant.TenantRepository;
import com.resolvex.tenant.user.TenantUser;
import com.resolvex.tenant.user.TenantUserRepository;

/**
 * Turns a verified token into our own view of the caller. The token only proves who the person is
 * (its subject). Their tenant and role are read from our database, so changing an attribute in the
 * user's Asgardeo profile can never move them into another tenant.
 */
@Component
public class TenantUserJwtConverter implements Converter<Jwt, AbstractAuthenticationToken> {

	private final TenantUserRepository users;

	private final TenantRepository tenants;

	public TenantUserJwtConverter(TenantUserRepository users, TenantRepository tenants) {
		this.users = users;
		this.tenants = tenants;
	}

	@Override
	public AbstractAuthenticationToken convert(Jwt jwt) {
		Optional<TenantUser> user = this.users.findByAsgardeoSub(jwt.getSubject());
		CurrentUser currentUser = user.map((found) -> resolve(found)).orElseGet(() -> unregistered(jwt));
		List<SimpleGrantedAuthority> authorities = currentUser.enabled()
				? List.of(new SimpleGrantedAuthority("ROLE_" + currentUser.role().name()))
				: List.of();
		return new TenantAuthenticationToken(jwt, currentUser, authorities);
	}

	private CurrentUser resolve(TenantUser user) {
		Optional<Tenant> tenant = this.tenants.findById(user.getTenantId());
		return new CurrentUser(user.getAsgardeoSub(), user.getEmail(), user.getFullName(), user.getTenantId(),
				tenant.map(Tenant::getCompanyName).orElse(null), tenant.map(Tenant::getStatus).orElse(null),
				user.getRole(), user.getStatus());
	}

	private CurrentUser unregistered(Jwt jwt) {
		return CurrentUser.unregistered(jwt.getSubject(), jwt.getClaimAsString("email"), jwt.getClaimAsString("name"));
	}

}
