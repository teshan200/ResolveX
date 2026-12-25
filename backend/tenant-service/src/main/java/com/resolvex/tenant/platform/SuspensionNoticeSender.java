package com.resolvex.tenant.platform;

/** Tells a company's administrator that their company was suspended. */
public interface SuspensionNoticeSender {

	void send(String toEmail, String recipientName, String companyName, String reason);

}
