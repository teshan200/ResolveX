package com.resolvex.tenant.verification;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** Sends the verification email through the SMTP server configured with {@code spring.mail.*}. */
@Component
@ConditionalOnProperty(prefix = "resolvex.mail", name = "mode", havingValue = "smtp")
class SmtpVerificationEmailSender implements VerificationEmailSender {

	private final JavaMailSender mailSender;

	private final String from;

	SmtpVerificationEmailSender(JavaMailSender mailSender, @Value("${resolvex.mail.from}") String from) {
		this.mailSender = mailSender;
		this.from = from;
	}

	@Override
	public void send(String toEmail, String recipientName, String verificationLink, Duration validFor) {
		SimpleMailMessage message = new SimpleMailMessage();
		message.setFrom(this.from);
		message.setTo(toEmail);
		message.setSubject("Verify your ResolveX email");
		message.setText("Hi " + recipientName + ",\n\n"
				+ "Confirm your work email to activate your ResolveX workspace:\n\n" + verificationLink + "\n\n"
				+ "This link works for " + describe(validFor) + " and can be used once. "
				+ "If you did not create a ResolveX account, you can ignore this email.\n");
		this.mailSender.send(message);
	}

	private static String describe(Duration duration) {
		long hours = duration.toHours();
		if (hours >= 1) {
			return hours + (hours == 1 ? " hour" : " hours");
		}
		long minutes = Math.max(1, duration.toMinutes());
		return minutes + (minutes == 1 ? " minute" : " minutes");
	}

}
