package com.resolvex.feedback.common;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/** The size limits themselves are set in application.yml and enforced by the web server; this is what the customer sees. */
class UploadLimitTests {

	@Test
	void anUploadOverTheLimitIsAnswered413WithAClearMessage() {
		ResponseEntity<ApiError> response = new GlobalExceptionHandler()
			.handleTooLarge(new MaxUploadSizeExceededException(10 * 1024 * 1024));

		assertEquals(413, response.getStatusCode().value());
		assertEquals(413, response.getBody().status());
		assertEquals("The photo is too large. Use a file up to 10 MB.", response.getBody().message());
	}

}
