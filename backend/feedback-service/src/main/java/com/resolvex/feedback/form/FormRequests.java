package com.resolvex.feedback.form;

import java.util.List;

/** What the web app sends. */
final class FormRequests {

	private FormRequests() {
	}

	/** A new form. Both fields are optional: the builder starts with "Untitled form" and no questions. */
	record Create(String name, List<FormQuestion> questions) {
	}

	/** Autosave: the whole draft, name and every question in order. Both are required. */
	record SaveDraft(String name, List<FormQuestion> questions) {
	}

	/** Activate ({@code true}) or deactivate ({@code false}) a form. Required. */
	record ChangeStatus(Boolean active) {
	}

}
