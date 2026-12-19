package com.resolvex.feedback.form;

import java.time.Instant;
import java.util.List;

/** What the web app receives. Field names and status labels match the admin web app. */
final class FormResponses {

	private FormResponses() {
	}

	/**
	 * One row of the Feedback forms list. A form with a live version and a newer draft shows as two rows (as in the
	 * Figma list: "v4 Published" and "v5 draft"), so {@code id} is the version id and {@code formId} opens the builder.
	 * {@code scope} comes from QR codes and {@code responses}/{@code completion} from submissions; none of these exist
	 * yet, so they are null.
	 */
	record FormRow(String id, String formId, String name, String scope, String version, String status,
			Long responses, Integer completion, Instant updatedAt) {
	}

	/** Counts for the status chips, over all of the tenant's rows (the search does not change them). */
	record Counts(long all, long published, long draft, long inactive) {
	}

	record FormList(List<FormRow> items, long total, Counts counts) {
	}

	/** One version as the builder needs it. {@code state} is Draft, Published or Retired. */
	record VersionView(String id, int number, String state, String name, List<FormQuestion> questions,
			Instant updatedAt, Instant publishedAt) {
	}

	/**
	 * A form opened in the builder. {@code status} is Published, Draft or Inactive (the form as a whole).
	 * {@code draft} is the version being edited, or null; {@code live} is the published version, or null.
	 */
	record FormDetail(String id, String status, boolean active, VersionView draft, VersionView live,
			Instant createdAt, Instant updatedAt) {
	}

	/**
	 * What a customer's form page receives: only the live version, with nothing about the tenant, drafts or older
	 * versions. {@code versionId} tells a submission which questions it answered.
	 */
	record PublicForm(String id, String versionId, int version, String name, List<FormQuestion> questions) {
	}

}
