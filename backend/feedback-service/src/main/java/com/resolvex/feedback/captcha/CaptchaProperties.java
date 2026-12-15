package com.resolvex.feedback.captcha;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cloudflare Turnstile settings ({@code resolvex.captcha} in application.yml).
 *
 * @param secretKey the secret key of the Turnstile widget (never the public site key, which only the customer app
 * has). Empty means no CAPTCHA is checked, which is meant for development only.
 * @param verifyUrl where tokens are checked; Cloudflare's address unless a test points it elsewhere
 */
@ConfigurationProperties(prefix = "resolvex.captcha")
public record CaptchaProperties(String secretKey, String verifyUrl) {

	public static final String CLOUDFLARE_VERIFY_URL = "https://challenges.cloudflare.com/turnstile/v0/siteverify";

	public CaptchaProperties {
		secretKey = (secretKey == null) ? "" : secretKey.strip();
		verifyUrl = (verifyUrl == null || verifyUrl.isBlank()) ? CLOUDFLARE_VERIFY_URL : verifyUrl.strip();
	}

	public boolean enabled() {
		return !this.secretKey.isEmpty();
	}

}
