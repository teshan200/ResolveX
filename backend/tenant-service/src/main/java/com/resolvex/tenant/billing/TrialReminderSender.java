package com.resolvex.tenant.billing;

/** Tells an administrator that the free trial is about to end. */
public interface TrialReminderSender {

	void send(String toEmail, String recipientName, String endsOn, String billingLink);

}
