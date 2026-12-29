package com.resolvex.tenant.passwordreset;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Development mode: the link is written to the log instead of being emailed. Never run production like this. */
@Component
@ConditionalOnProperty(prefix = "resolvex.mail", name = "mode", havingValue = "log", matchIfMissing = true)
class LoggingPasswordResetSender implements PasswordResetSender {

	private static final Logger log = LoggerFactory.getLogger(LoggingPasswordResetSender.class);

	@Override
	public void send(String toEmail, String recipientName, String resetLink) {
		log.warn("DEVELOPMENT MODE (resolvex.mail.mode=log): no email was sent to {}. Password reset link: {}", toEmail,
				resetLink);
	}

}
