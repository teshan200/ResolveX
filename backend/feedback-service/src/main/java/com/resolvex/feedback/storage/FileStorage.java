package com.resolvex.feedback.storage;

import java.time.Duration;

/**
 * Where uploaded files (customers' photos) are kept. The rest of the service only knows this interface, so the
 * place (AWS S3 today) can change without touching the submission code. The database stores only the {@code key} of
 * a file, never the file itself.
 */
public interface FileStorage {

	/** Saves the file under the key, replacing anything already there. */
	void put(String key, byte[] content, String contentType);

	/** Removes a file. Used to clean up when a submission could not be saved, so it never fails the caller. */
	void delete(String key);

	/**
	 * A temporary link that lets whoever holds it read the file, for example a staff member viewing a photo. The
	 * storage itself stays private; the link stops working after {@code validFor}.
	 */
	String signedUrl(String key, Duration validFor);

}
