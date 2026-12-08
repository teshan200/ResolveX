package com.resolvex.feedback.security;

import java.util.List;

import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;

final class AsgardeoJwtValidators {

	private AsgardeoJwtValidators() {
	}

	/** Expiry and start time, the issuer, and the audience. The signature is checked by the decoder. */
	static OAuth2TokenValidator<Jwt> create(AsgardeoProperties properties) {
		// Not JwtValidators.createDefaultWithIssuer: it also requires the header type "JWT", which would reject
		// Asgardeo's "at+jwt". The same checks are listed here, with our own type check instead.
		OAuth2TokenValidator<Jwt> issuerAndTimestamps = new DelegatingOAuth2TokenValidator<>(
				new JwtTimestampValidator(), new JwtIssuerValidator(properties.issuer()));
		OAuth2TokenValidator<Jwt> audience = new JwtClaimValidator<List<String>>("aud",
				(aud) -> aud != null && aud.stream().anyMatch(properties.audiences()::contains));
		return new DelegatingOAuth2TokenValidator<>(issuerAndTimestamps, audience, TOKEN_TYPE);
	}

	/** The header type must be absent, "JWT", or "at+jwt" (what Asgardeo uses for access tokens). */
	private static final OAuth2TokenValidator<Jwt> TOKEN_TYPE = (jwt) -> {
		Object type = jwt.getHeaders().get("typ");
		if (type == null || "JWT".equalsIgnoreCase(type.toString()) || "at+jwt".equalsIgnoreCase(type.toString())) {
			return OAuth2TokenValidatorResult.success();
		}
		return OAuth2TokenValidatorResult
			.failure(new OAuth2Error("invalid_token", "The token type is not accepted", null));
	};

}
