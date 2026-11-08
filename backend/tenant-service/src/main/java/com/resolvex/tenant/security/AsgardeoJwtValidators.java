package com.resolvex.tenant.security;

import java.util.List;

import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;

final class AsgardeoJwtValidators {

	private AsgardeoJwtValidators() {
	}

	/** Expiry and start time, the issuer, and the audience. The signature is checked by the decoder. */
	static OAuth2TokenValidator<Jwt> create(AsgardeoProperties properties) {
		OAuth2TokenValidator<Jwt> issuerAndTimestamps = JwtValidators.createDefaultWithIssuer(properties.issuer());
		OAuth2TokenValidator<Jwt> audience = new JwtClaimValidator<List<String>>("aud",
				(aud) -> aud != null && aud.stream().anyMatch(properties.audiences()::contains));
		return new DelegatingOAuth2TokenValidator<>(issuerAndTimestamps, audience);
	}

}
