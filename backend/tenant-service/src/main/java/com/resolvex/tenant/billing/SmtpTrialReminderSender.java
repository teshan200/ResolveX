package com.resolvex.tenant.billing;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "resolvex.mail", name = "mode", havingValue = "smtp")
class SmtpTrialReminderSender implements TrialReminderSender {

	private final JavaMailSender mailSender;

	private final String from;

	SmtpTrialReminderSender(JavaMailSender mailSender, @Value("${resolvex.mail.from}") String from) {
		this.mailSender = mailSender;
		this.from = from;
	}

	@Override
	public void send(String toEmail, String recipientName, String endsOn, String billingLink) {
		SimpleMailMessage message = new SimpleMailMessage();
		message.setFrom(this.from);
		message.setTo(toEmail);
		message.setSubject("Your ResolveX free trial ends on " + endsOn);
		message.setText("Hi " + recipientName + ",\n\nYour free trial ends on " + endsOn
				+ ". Subscribe to keep your team working without interruption:\n\n" + billingLink + "\n");
		this.mailSender.send(message);
	}

}
