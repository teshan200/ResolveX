package com.resolvex.tenant.verification;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Development mode: no email leaves the machine, the link is written to the log instead. The link
 * is as good as a password for activating the tenant, so never run production in this mode.
 */
@Component
@ConditionalOnProperty(prefix = "resolvex.mail", name = "mode", havingValue = "log", matchIfMissing = true)
class LoggingVerificationEmailSender implements VerificationEmailSender {

	private static final Logger log = LoggerFactory.getLogger(LoggingVerificationEmailSender.class);

	@Override
	public void send(String toEmail, String recipientName, String verificationLink, Duration validFor) {
		log.warn("DEVELOPMENT MODE (resolvex.mail.mode=log): no email was sent to {}. Verification link: {}", toEmail,
				verificationLink);
	}

}
