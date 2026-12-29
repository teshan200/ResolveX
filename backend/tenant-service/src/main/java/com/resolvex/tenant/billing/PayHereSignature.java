package com.resolvex.tenant.billing;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

/** PayHere's signatures. MD5 is what their API requires; it is not our choice. */
final class PayHereSignature {

	private PayHereSignature() {
	}

	static String checkout(String merchantId, String orderId, String amount, String currency, String secret) {
		return md5(merchantId + orderId + amount + currency + md5(secret));
	}

	static String notification(String merchantId, String orderId, String amount, String currency, String statusCode,
			String secret) {
		return md5(merchantId + orderId + amount + currency + statusCode + md5(secret));
	}

	private static String md5(String value) {
		try {
			byte[] digest = MessageDigest.getInstance("MD5").digest(value.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest).toUpperCase(Locale.ROOT);
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("MD5 is not available", ex);
		}
	}

}
