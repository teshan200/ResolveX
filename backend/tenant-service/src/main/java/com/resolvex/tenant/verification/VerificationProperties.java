package com.resolvex.tenant.verification;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code frontendBaseUrl} is where the link in the email points (the web app), {@code tokenTtl} how
 * long a link stays valid, and {@code resendCooldown} the minimum wait between two emails.
 */
@ConfigurationProperties(prefix = "resolvex.verification")
public record VerificationProperties(String frontendBaseUrl, Duration tokenTtl, Duration resendCooldown) {

}
