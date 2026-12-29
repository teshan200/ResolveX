package com.resolvex.feedback.form;

import java.util.Arrays;
import java.util.Optional;

/**
 * The question types of the form builder. {@code wire} is the value the admin web app uses
 * ({@code builder.ts}) and the value stored in the questions JSON.
 */
public enum QuestionType {

	RATING("rating", false),

	TEXT("text", false),

	CHOICE("choice", true),

	DROPDOWN("dropdown", true),

	TILES("tiles", true),

	PHOTO("photo", false),

	CONTACT("contact", false),

	SECTION("section", false),

	/** The free-text question every form has exactly once, always required. Answered like {@link #TEXT}. */
	FEEDBACK("feedback", false);

	private final String wire;

	private final boolean hasOptions;

	QuestionType(String wire, boolean hasOptions) {
		this.wire = wire;
		this.hasOptions = hasOptions;
	}

	public String wire() {
		return this.wire;
	}

	/** Choice, dropdown and tiles questions offer a list of options; the others never have options. */
	public boolean hasOptions() {
		return this.hasOptions;
	}

	public static Optional<QuestionType> fromWire(String value) {
		return Arrays.stream(values()).filter((type) -> type.wire.equals(value)).findFirst();
	}

}
