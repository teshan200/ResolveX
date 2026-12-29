package com.resolvex.tenant.invitation;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * For now no email leaves the machine: the link is written to the log of this service, and whoever runs it passes
 * it on. The link lets its holder choose the password of the account, so keep this log private.
 * SmtpInvitationSender sends real email when resolvex.mail.mode is smtp.
 */
@Component
@ConditionalOnProperty(prefix = "resolvex.mail", name = "mode", havingValue = "log", matchIfMissing = true)
class LoggingInvitationSender implements InvitationSender {

	private static final Logger log = LoggerFactory.getLogger(LoggingInvitationSender.class);

	@Override
	public void send(String toEmail, String recipientName, String companyName, String invitationLink,
			Duration validFor) {
		log.warn("EMPLOYEE INVITE: no email was sent to {} ({}, {}). Set-password link (valid {} hours): {}", toEmail,
				recipientName, companyName, validFor.toHours(), invitationLink);
	}

}
