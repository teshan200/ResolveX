package com.resolvex.feedback.submission;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

class TrackingCodesTests {

	/** The same pattern the database enforces in ck_submissions_tracking_code. */
	private static final Pattern FORMAT = Pattern.compile("^RX-[A-HJ-NP-Z2-9]{8}$");

	@Test
	void everyCodeHasTheAgreedFormat() {
		for (int i = 0; i < 5000; i++) {
			String code = TrackingCodes.next();
			assertTrue(FORMAT.matcher(code).matches(), code);
		}
	}

	@Test
	void codesAreRandomNotARunningNumber() {
		Set<String> codes = new HashSet<>();
		for (int i = 0; i < 5000; i++) {
			codes.add(TrackingCodes.next());
		}
		assertEquals(5000, codes.size());
	}

	@Test
	void theAlphabetLeavesOutLookAlikeCharacters() {
		for (char c : "01IO".toCharArray()) {
			assertTrue(TrackingCodes.ALPHABET.indexOf(c) < 0, "contains " + c);
		}
		assertEquals(32, TrackingCodes.ALPHABET.length());
	}

}
