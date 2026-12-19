package com.resolvex.feedback.qr;

/** What the web app sends. */
final class QrRequests {

	private QrRequests() {
	}

	/** A new QR code. The branch is never sent: it is the branch of the signed-in branch manager. */
	record Create(String name, String formId) {
	}

	/** Enable or disable: {@code {"enabled": false}}. */
	record ChangeStatus(Boolean enabled) {
	}

}
