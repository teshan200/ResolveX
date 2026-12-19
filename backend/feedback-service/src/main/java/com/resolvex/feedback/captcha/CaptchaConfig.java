package com.resolvex.feedback.captcha;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
@EnableConfigurationProperties(CaptchaProperties.class)
class CaptchaConfig {

	private static final Logger log = LoggerFactory.getLogger(CaptchaConfig.class);

	/**
	 * Turnstile when a secret key is set. Without one, submissions are accepted without a CAPTCHA, so a developer can
	 * run the service without a Cloudflare account; this is logged so it is not missed in a real deployment.
	 */
	@Bean
	CaptchaVerifier captchaVerifier(RestClient.Builder builder, CaptchaProperties properties) {
		if (properties.enabled()) {
			return new TurnstileVerifier(builder, properties);
		}
		log.warn("No Turnstile secret key is set (TURNSTILE_SECRET_KEY): submissions are NOT checked for bots.");
		return (token, address) -> true;
	}

}
