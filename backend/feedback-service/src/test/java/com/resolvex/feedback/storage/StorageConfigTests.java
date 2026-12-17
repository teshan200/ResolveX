package com.resolvex.feedback.storage;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import com.resolvex.feedback.common.ApiException;

class StorageConfigTests {

	private static StorageProperties settings(String bucket, String region, String key, String secret, String endpoint) {
		return new StorageProperties(bucket, region, key, secret, endpoint);
	}

	@Test
	void withoutABucketThereIsNoPhotoStorageButNothingBreaks() {
		for (String empty : new String[] { null, "", "   " }) {
			FileStorage storage = StorageConfig.create(settings(empty, null, null, null, null));
			assertInstanceOf(UnconfiguredFileStorage.class, storage);

			ApiException ex = assertThrows(ApiException.class, () -> storage.put("k", new byte[] { 1 }, "image/png"));
			assertEquals(503, ex.status());
			assertEquals("Photo uploads are not set up on this server", ex.getMessage());
			assertThrows(ApiException.class, () -> storage.signedUrl("k", Duration.ofMinutes(1)));
			assertDoesNotThrow(() -> storage.delete("k"));
		}
	}

	@Test
	void aBucketNeedsARegion() {
		IllegalStateException ex = assertThrows(IllegalStateException.class,
				() -> StorageConfig.create(settings("photos", "", null, null, null)));
		assertTrue(ex.getMessage().contains("AWS_REGION"));
	}

	@Test
	void theAccessKeyAndSecretComeTogetherOrNotAtAll() {
		assertThrows(IllegalStateException.class,
				() -> StorageConfig.create(settings("photos", "ap-south-1", "AKIAFAKEFAKEFAKE", "", null)));
		assertThrows(IllegalStateException.class,
				() -> StorageConfig.create(settings("photos", "ap-south-1", "", "only-a-secret", null)));
	}

	@Test
	void aFullSettingGivesS3Storage() throws Exception {
		FileStorage storage = StorageConfig
			.create(settings("photos", "ap-south-1", "AKIAFAKEFAKEFAKE", "not-a-real-secret", null));
		try {
			assertInstanceOf(S3FileStorage.class, storage);
			assertTrue(storage.signedUrl("k", Duration.ofMinutes(1)).contains("photos"));
		}
		finally {
			((AutoCloseable) storage).close();
		}
	}

	@Test
	void anotherS3CompatibleStoreCanBeUsedByItsAddress() throws Exception {
		FileStorage storage = StorageConfig
			.create(settings("photos", "ap-south-1", "AKIAFAKEFAKEFAKE", "not-a-real-secret", "http://localhost:9000"));
		try {
			String url = storage.signedUrl("k", Duration.ofMinutes(1));
			assertTrue(url.startsWith("http://localhost:9000/photos/k"), url);
		}
		finally {
			((AutoCloseable) storage).close();
		}
	}
}
