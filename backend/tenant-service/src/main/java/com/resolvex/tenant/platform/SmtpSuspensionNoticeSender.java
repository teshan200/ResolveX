package com.resolvex.tenant.platform;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** Sends the suspension notice through the SMTP server configured with {@code spring.mail.*}. */
@Component
@ConditionalOnProperty(prefix = "resolvex.mail", name = "mode", havingValue = "smtp")
class SmtpSuspensionNoticeSender implements SuspensionNoticeSender {

	private final JavaMailSender mailSender;

	private final String from;

	SmtpSuspensionNoticeSender(JavaMailSender mailSender, @Value("${resolvex.mail.from}") String from) {
		this.mailSender = mailSender;
		this.from = from;
	}

	@Override
	public void send(String toEmail, String recipientName, String companyName, String reason) {
		SimpleMailMessage message = new SimpleMailMessage();
		message.setFrom(this.from);
		message.setTo(toEmail);
		message.setSubject("Your ResolveX account has been suspended");
		message.setText("Hi " + recipientName + ",\n\n" + companyName + " has been suspended on ResolveX.\n\n"
				+ "Reason: " + reason + "\n\nContact ResolveX support if you have questions.\n");
		this.mailSender.send(message);
	}

}
