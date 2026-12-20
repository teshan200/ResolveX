package com.resolvex.tenant.passwordreset;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** Sends the reset email through the SMTP server configured with {@code spring.mail.*}. */
@Component
@ConditionalOnProperty(prefix = "resolvex.mail", name = "mode", havingValue = "smtp")
class SmtpPasswordResetSender implements PasswordResetSender {

	private final JavaMailSender mailSender;

	private final String from;

	SmtpPasswordResetSender(JavaMailSender mailSender, @Value("${resolvex.mail.from}") String from) {
		this.mailSender = mailSender;
		this.from = from;
	}

	@Override
	public void send(String toEmail, String recipientName, String resetLink) {
		SimpleMailMessage message = new SimpleMailMessage();
		message.setFrom(this.from);
		message.setTo(toEmail);
		message.setSubject("Reset your ResolveX password");
		message.setText("Hi " + recipientName + ",\n\nChoose a new password here:\n\n" + resetLink + "\n\n"
				+ "This link works for 1 hour and can be used once. If you did not ask for it, ignore this email.\n");
		this.mailSender.send(message);
	}

}
