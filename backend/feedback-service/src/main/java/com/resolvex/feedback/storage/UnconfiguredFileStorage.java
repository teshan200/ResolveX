package com.resolvex.feedback.storage;

import java.time.Duration;

import com.resolvex.feedback.common.ApiException;

/**
 * Used when no bucket is set (for example on a developer's laptop or in tests). The service still starts; only an
 * attempt to store or open a photo is refused.
 */
public class UnconfiguredFileStorage implements FileStorage {

	static final String MESSAGE = "Photo uploads are not set up on this server";

	@Override
	public void put(String key, byte[] content, String contentType) {
		throw ApiException.serviceUnavailable(MESSAGE);
	}

	@Override
	public void delete(String key) {
		// Nothing was ever stored, so there is nothing to remove.
	}

	@Override
	public String signedUrl(String key, Duration validFor) {
		throw ApiException.serviceUnavailable(MESSAGE);
	}

}
