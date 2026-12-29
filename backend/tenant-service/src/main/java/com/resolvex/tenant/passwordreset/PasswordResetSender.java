package com.resolvex.tenant.passwordreset;

/** Delivers the message with the link where a person chooses a new password. */
public interface PasswordResetSender {

	void send(String toEmail, String recipientName, String resetLink);

}
