package com.resolvex.tenant.platform;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The first super admin, taken from settings only the person running the service controls. The password
 * is only used once, to create the login, and should be removed from the settings afterwards.
 */
@ConfigurationProperties(prefix = "resolvex.superadmin")
public record SuperAdminProperties(String email, String password, String name) {

	boolean configured() {
		return this.email != null && !this.email.isBlank() && this.password != null && !this.password.isBlank();
	}

	@Override
	public String toString() {
		return "SuperAdminProperties[email=" + this.email + ", password=<hidden>]";
	}

}
