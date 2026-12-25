package com.resolvex.tenant.platform;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Development mode: the notice is written to the log instead of being emailed. */
@Component
@ConditionalOnProperty(prefix = "resolvex.mail", name = "mode", havingValue = "log", matchIfMissing = true)
class LoggingSuspensionNoticeSender implements SuspensionNoticeSender {

	private static final Logger log = LoggerFactory.getLogger(LoggingSuspensionNoticeSender.class);

	@Override
	public void send(String toEmail, String recipientName, String companyName, String reason) {
		log.warn("DEVELOPMENT MODE (resolvex.mail.mode=log): no email was sent to {}. {} was suspended: {}", toEmail,
				companyName, reason);
	}

}
