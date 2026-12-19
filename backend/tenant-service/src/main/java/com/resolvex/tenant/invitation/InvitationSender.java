package com.resolvex.tenant.invitation;

import java.time.Duration;

/** Delivers the "you have been invited" message with the link where the person chooses their password. */
public interface InvitationSender {

	void send(String toEmail, String recipientName, String companyName, String invitationLink, Duration validFor);

}
