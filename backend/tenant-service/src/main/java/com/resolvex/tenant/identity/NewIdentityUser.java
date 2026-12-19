package com.resolvex.tenant.identity;

import java.util.UUID;

/** What we ask the identity provider to create. The password is passed on and never stored by us. */
public record NewIdentityUser(String email, String password, String givenName, String familyName, String phone,
		UUID tenantId) {

	@Override
	public String toString() {
		return "NewIdentityUser[email=" + this.email + ", tenantId=" + this.tenantId + ", password=<hidden>]";
	}

}
