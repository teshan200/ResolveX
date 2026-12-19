package com.resolvex.feedback.submission;

import java.security.SecureRandom;

/**
 * Makes the code a customer keeps to follow their case, for example {@code RX-7K4M9Q2X}. It is random, never a
 * running number, so one customer cannot guess another's code. The alphabet has no 0, O, 1 or I, so a code is easy to
 * read out or type. The database checks the same format (see {@code ck_submissions_tracking_code}).
 */
final class TrackingCodes {

	static final String PREFIX = "RX-";

	static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

	static final int LENGTH = 8;

	private static final SecureRandom RANDOM = new SecureRandom();

	private TrackingCodes() {
	}

	static String next() {
		StringBuilder code = new StringBuilder(PREFIX);
		for (int i = 0; i < LENGTH; i++) {
			code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
		}
		return code.toString();
	}

}
