package com.resolvex.tenant.identity;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * How this service calls Asgardeo's management API as itself (the machine-to-machine application).
 * {@code clientSecret} is a secret: it comes from the environment or a git-ignored {@code .env}.
 * {@code userStoreDomain} is the writable user store new users are created in; Asgardeo refuses to
 * create a user whose name has no domain prefix ("User store is read only").
 */
@ConfigurationProperties(prefix = "resolvex.asgardeo.api")
public record AsgardeoApiProperties(String baseUrl, String clientId, String clientSecret, List<String> scopes,
		String userStoreDomain) {

	@Override
	public String toString() {
		return "AsgardeoApiProperties[baseUrl=" + this.baseUrl + ", clientId=" + this.clientId
				+ ", clientSecret=<hidden>, scopes=" + this.scopes + ", userStoreDomain=" + this.userStoreDomain + "]";
	}

}
