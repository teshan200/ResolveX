package com.resolvex.feedback.security;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Where Asgardeo's tokens come from. {@code issuer} must match the {@code iss} claim exactly,
 * {@code jwksUri} is where the signing keys are published, and a token is only accepted when
 * its {@code aud} claim contains one of {@code audiences} (our front-end application ids).
 */
@ConfigurationProperties(prefix = "resolvex.asgardeo")
public record AsgardeoProperties(String issuer, String jwksUri, List<String> audiences) {

}
