package com.resolvex.tenant.invitation;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/** Random secrets: invitation tokens (stored only as a hash) and the placeholder password nobody ever sees. */
final class Tokens {

	private static final SecureRandom RANDOM = new SecureRandom();

	private static final String UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";

	private static final String LOWER = "abcdefghijkmnopqrstuvwxyz";

	private static final String DIGITS = "23456789";

	private static final String SYMBOLS = "!@#$%^&*-_=+";

	private Tokens() {
	}

	/** 256 random bits, so a link cannot be guessed. */
	static String newToken() {
		byte[] bytes = new byte[32];
		RANDOM.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	static String hash(String token) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256 is not available", ex);
		}
	}

	/**
	 * A long random password that meets any usual policy. Asgardeo needs one to create an account; the employee
	 * replaces it through their invitation link before ever signing in, and nobody (including us) learns it.
	 */
	static String placeholderPassword() {
		String all = UPPER + LOWER + DIGITS + SYMBOLS;
		StringBuilder password = new StringBuilder();
		password.append(pick(UPPER)).append(pick(LOWER)).append(pick(DIGITS)).append(pick(SYMBOLS));
		for (int i = 0; i < 28; i++) {
			password.append(pick(all));
		}
		return password.toString();
	}

	private static char pick(String from) {
		return from.charAt(RANDOM.nextInt(from.length()));
	}

}
