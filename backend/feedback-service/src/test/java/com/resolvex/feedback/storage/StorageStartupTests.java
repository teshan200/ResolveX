package com.resolvex.feedback.storage;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * The service starts with no bucket, which is how a developer runs it before AWS is set up. The property is set here
 * so a real bucket in a developer's .env file never makes the test talk to AWS.
 */
@SpringBootTest(properties = "resolvex.storage.bucket=")
class StorageStartupTests {

	@Autowired
	private FileStorage storage;

	@Test
	void theServiceStartsAndUsesTheUnconfiguredStorage() {
		assertInstanceOf(UnconfiguredFileStorage.class, this.storage);
	}

}
