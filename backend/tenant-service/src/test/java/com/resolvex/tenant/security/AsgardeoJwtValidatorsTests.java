package com.resolvex.tenant.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

/** Fake tokens signed with a throwaway key: no network and no real Asgardeo account needed. */
class AsgardeoJwtValidatorsTests {

	private static final String ISSUER = "https://issuer.test/oauth2/token";

	private static final String AUDIENCE = "our-spa-client-id";

	private static KeyPair trustedKey;

	private static KeyPair otherKey;

	private static JwtDecoder decoder;

	@BeforeAll
	static void createKeysAndDecoder() throws Exception {
		KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
		generator.initialize(2048);
		trustedKey = generator.generateKeyPair();
		otherKey = generator.generateKeyPair();
		// Same setting as SecurityConfig: Nimbus's own type check is off and our validator does it.
		NimbusJwtDecoder nimbus = NimbusJwtDecoder.withPublicKey((RSAPublicKey) trustedKey.getPublic())
			.validateType(false)
			.build();
		nimbus.setJwtValidator(AsgardeoJwtValidators
				.create(new AsgardeoProperties(ISSUER, "https://issuer.test/oauth2/jwks", List.of(AUDIENCE))));
		decoder = nimbus;
	}

	@Test
	void acceptsAValidToken() throws Exception {
		String token = token(trustedKey, ISSUER, AUDIENCE, Instant.now().plus(1, ChronoUnit.HOURS));

		assertThat(decoder.decode(token).getSubject()).isEqualTo("user-1");
	}

	@Test
	void rejectsATokenFromAnotherIssuer() throws Exception {
		String token = token(trustedKey, "https://evil.test/oauth2/token", AUDIENCE,
				Instant.now().plus(1, ChronoUnit.HOURS));

		assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
	}

	@Test
	void rejectsATokenIssuedForAnotherApplication() throws Exception {
		String token = token(trustedKey, ISSUER, "some-other-client-id", Instant.now().plus(1, ChronoUnit.HOURS));

		assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
	}

	@Test
	void rejectsAnExpiredToken() throws Exception {
		String token = token(trustedKey, ISSUER, AUDIENCE, Instant.now().minus(10, ChronoUnit.MINUTES));

		assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
	}

	@Test
	void rejectsATokenSignedWithAnUntrustedKey() throws Exception {
		String token = token(otherKey, ISSUER, AUDIENCE, Instant.now().plus(1, ChronoUnit.HOURS));

		assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
	}

	@Test
	void acceptsTheAccessTokenTypeAsgardeoUses() throws Exception {
		String token = token(trustedKey, ISSUER, AUDIENCE, Instant.now().plus(1, ChronoUnit.HOURS),
				new JOSEObjectType("at+jwt"));

		assertThat(decoder.decode(token).getSubject()).isEqualTo("user-1");
	}

	@Test
	void acceptsATokenWithoutATypeHeader() throws Exception {
		String token = token(trustedKey, ISSUER, AUDIENCE, Instant.now().plus(1, ChronoUnit.HOURS), null);

		assertThat(decoder.decode(token).getSubject()).isEqualTo("user-1");
	}

	@Test
	void rejectsAnUnexpectedTokenType() throws Exception {
		String token = token(trustedKey, ISSUER, AUDIENCE, Instant.now().plus(1, ChronoUnit.HOURS),
				new JOSEObjectType("logout+jwt"));

		assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
	}

	private static String token(KeyPair signingKey, String issuer, String audience, Instant expiresAt)
			throws Exception {
		return token(signingKey, issuer, audience, expiresAt, JOSEObjectType.JWT);
	}

	private static String token(KeyPair signingKey, String issuer, String audience, Instant expiresAt,
			JOSEObjectType type) throws Exception {
		JWTClaimsSet claims = new JWTClaimsSet.Builder()
			.subject("user-1")
			.issuer(issuer)
			.audience(audience)
			.issueTime(Date.from(Instant.now().minus(1, ChronoUnit.MINUTES)))
			.expirationTime(Date.from(expiresAt))
			.build();
		SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).type(type).build(), claims);
		jwt.sign(new RSASSASigner(signingKey.getPrivate()));
		return jwt.serialize();
	}

}
