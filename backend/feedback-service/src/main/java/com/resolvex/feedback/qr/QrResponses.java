package com.resolvex.feedback.qr;

import java.time.Instant;
import java.util.List;

/** What the web app receives. */
final class QrResponses {

	private QrResponses() {
	}

	/**
	 * One QR code as a row. {@code code} is the readable id (QR-COL-0001); {@code id} is the technical one used in
	 * the API paths. {@code form} is the form's current name and {@code formVersion} its live version ("v4").
	 */
	record QrView(String id, String code, String name, String branchId, String branch, String formId, String form,
			String formVersion, String createdBy, String createdByRole, Instant createdAt, boolean enabled,
			long scans30Days) {
	}

	/** Counts for the status chips, over everything the caller may see (the filters do not change them). */
	record Counts(long all, long enabled, long disabled) {
	}

	record QrList(List<QrView> items, long total, int pageCount, Counts counts) {
	}

	/** A QR code with its picture. {@code svg} is the QR code drawn by the server, safe to show as it is. */
	record QrDetail(QrView qr, String scanUrl, String svg) {
	}

	record Option(String id, String name) {
	}

	/** Choices for the filters: the branches and forms that have QR codes the caller can see. */
	record Filters(List<Option> branches, List<Option> forms) {
	}

	/** A published, active form a QR code can be generated for. */
	record FormOption(String id, String name, String version) {
	}

	record FormOptions(List<FormOption> items) {
	}

	/** What a customer's phone receives when it opens a QR code: the branch and the live form. */
	record PublicQr(String code, String branch, String formId, String versionId, int version, String name,
			List<com.resolvex.feedback.form.FormQuestion> questions) {
	}

}
