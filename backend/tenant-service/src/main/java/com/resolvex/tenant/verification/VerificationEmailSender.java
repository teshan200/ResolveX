package com.resolvex.tenant.verification;

import java.time.Duration;

/** Delivers the "confirm your email" message. Which implementation is used depends on {@code resolvex.mail.mode}. */
public interface VerificationEmailSender {

	void send(String toEmail, String recipientName, String verificationLink, Duration validFor);

}
