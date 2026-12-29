package com.resolvex.tenant.billing;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "resolvex.mail", name = "mode", havingValue = "log", matchIfMissing = true)
class LoggingTrialReminderSender implements TrialReminderSender {

	private static final Logger log = LoggerFactory.getLogger(LoggingTrialReminderSender.class);

	@Override
	public void send(String toEmail, String recipientName, String endsOn, String billingLink) {
		log.warn("DEVELOPMENT MODE (resolvex.mail.mode=log): no email was sent to {}. Trial ends {}: {}", toEmail,
				endsOn, billingLink);
	}

}
