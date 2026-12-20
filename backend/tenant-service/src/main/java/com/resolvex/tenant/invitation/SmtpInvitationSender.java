package com.resolvex.tenant.invitation;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** Sends the invitation email through the SMTP server configured with {@code spring.mail.*}. */
@Component
@ConditionalOnProperty(prefix = "resolvex.mail", name = "mode", havingValue = "smtp")
class SmtpInvitationSender implements InvitationSender {

	private final JavaMailSender mailSender;

	private final String from;

	SmtpInvitationSender(JavaMailSender mailSender, @Value("${resolvex.mail.from}") String from) {
		this.mailSender = mailSender;
		this.from = from;
	}

	@Override
	public void send(String toEmail, String recipientName, String companyName, String invitationLink,
			Duration validFor) {
		SimpleMailMessage message = new SimpleMailMessage();
		message.setFrom(this.from);
		message.setTo(toEmail);
		message.setSubject("You have been invited to " + companyName + " on ResolveX");
		message.setText("Hi " + recipientName + ",\n\n" + companyName
				+ " created a ResolveX account for you. Choose your password here:\n\n" + invitationLink + "\n\n"
				+ "This link works for " + Math.max(1, validFor.toHours()) + " hours and can be used once.\n");
		this.mailSender.send(message);
	}

}
