package com.resolvex.tenant.identity;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * How this service calls Asgardeo's management API as itself (the machine-to-machine application).
 * {@code clientSecret} is a secret: it comes from the environment or a git-ignored {@code .env}.
 */
@ConfigurationProperties(prefix = "resolvex.asgardeo.api")
public record AsgardeoApiProperties(String baseUrl, String clientId, String clientSecret, List<String> scopes) {

	@Override
	public String toString() {
		return "AsgardeoApiProperties[baseUrl=" + this.baseUrl + ", clientId=" + this.clientId
				+ ", clientSecret=<hidden>, scopes=" + this.scopes + "]";
	}

}
