package com.resolvex.tenant.verification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

@ExtendWith(OutputCaptureExtension.class)
class VerificationEmailSenderTests {

	private static final String LINK = "http://localhost:5173/verify-email/confirm?token=abc123";

	@Test
	void smtpModeSendsAPlainEmailWithTheLink() {
		JavaMailSender mailSender = mock(JavaMailSender.class);
		SmtpVerificationEmailSender sender = new SmtpVerificationEmailSender(mailSender, "no-reply@resolvex.test");

		sender.send("marcus@spicegarden.lk", "Marcus", LINK, Duration.ofHours(24));

		ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(mailSender).send(sent.capture());
		SimpleMailMessage message = sent.getValue();
		assertThat(message.getFrom()).isEqualTo("no-reply@resolvex.test");
		assertThat(message.getTo()).containsExactly("marcus@spicegarden.lk");
		assertThat(message.getSubject()).isEqualTo("Verify your ResolveX email");
		assertThat(message.getText()).contains("Hi Marcus").contains(LINK).contains("24 hours");
	}

	@Test
	void smtpModeDescribesShortLifetimesInMinutes() {
		JavaMailSender mailSender = mock(JavaMailSender.class);
		SmtpVerificationEmailSender sender = new SmtpVerificationEmailSender(mailSender, "no-reply@resolvex.test");

		sender.send("a@example.com", "A", LINK, Duration.ofMinutes(30));

		ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(mailSender).send(sent.capture());
		assertThat(sent.getValue().getText()).contains("30 minutes");
	}

	@Test
	void developmentModeOnlyWritesTheLinkToTheLog(CapturedOutput output) {
		new LoggingVerificationEmailSender().send("marcus@spicegarden.lk", "Marcus", LINK, Duration.ofHours(24));

		assertThat(output.getAll()).contains("no email was sent").contains(LINK);
	}

}
