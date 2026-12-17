package com.resolvex.feedback.storage;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.resolvex.feedback.common.ApiException;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/** The S3 storage with a fake S3 client. The link signing is real, but it needs no network and uses made-up keys. */
class S3FileStorageTests {

	private static final String BUCKET = "resolvex-test-photos";

	private S3Client client;

	private S3Presigner presigner;

	private S3FileStorage storage;

	@BeforeEach
	void aStorageOverAFakeClient() {
		this.client = mock(S3Client.class);
		this.presigner = S3Presigner.builder()
			.region(Region.of("ap-south-1"))
			.credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("AKIAFAKEFAKEFAKE", "not-a-real-secret")))
			.build();
		this.storage = new S3FileStorage(this.client, this.presigner, BUCKET);
	}

	@Test
	void aFileIsSavedToTheBucketWithItsKeyAndType() {
		byte[] photo = { 1, 2, 3, 4 };
		this.storage.put("tenants/t/submissions/s/photo.jpg", photo, "image/jpeg");

		ArgumentCaptor<PutObjectRequest> request = ArgumentCaptor.forClass(PutObjectRequest.class);
		verify(this.client).putObject(request.capture(), any(RequestBody.class));
		assertEquals(BUCKET, request.getValue().bucket());
		assertEquals("tenants/t/submissions/s/photo.jpg", request.getValue().key());
		assertEquals("image/jpeg", request.getValue().contentType());
		assertEquals(4L, request.getValue().contentLength());
		assertEquals("private, max-age=0", request.getValue().cacheControl());
	}

	@Test
	void aFailureInAwsIsHiddenFromTheCustomer() {
		when(this.client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
			.thenThrow(SdkClientException.create("Unable to connect to bucket resolvex-test-photos with key AKIA..."));

		ApiException ex = assertThrows(ApiException.class, () -> this.storage.put("k", new byte[] { 1 }, "image/png"));
		assertEquals(503, ex.status());
		assertEquals("We could not save your photo right now. Please try again.", ex.getMessage());
	}

	@Test
	void aFileIsRemovedByKey() {
		this.storage.delete("tenants/t/submissions/s/photo.jpg");

		ArgumentCaptor<DeleteObjectRequest> request = ArgumentCaptor.forClass(DeleteObjectRequest.class);
		verify(this.client).deleteObject(request.capture());
		assertEquals(BUCKET, request.getValue().bucket());
		assertEquals("tenants/t/submissions/s/photo.jpg", request.getValue().key());
	}

	@Test
	void aFailedCleanupNeverFailsTheCaller() {
		when(this.client.deleteObject(any(DeleteObjectRequest.class))).thenThrow(SdkClientException.create("offline"));
		assertDoesNotThrow(() -> this.storage.delete("k"));
	}

	@Test
	void aSignedLinkPointsAtTheFileAndExpires() {
		String url = this.storage.signedUrl("tenants/t/submissions/s/photo.jpg", Duration.ofMinutes(5));

		assertTrue(url.startsWith("https://"), url);
		assertTrue(url.contains(BUCKET), url);
		assertTrue(url.contains("tenants/t/submissions/s/photo.jpg"), url);
		assertTrue(url.contains("X-Amz-Signature="), url);
		assertTrue(url.contains("X-Amz-Expires=300"), url);
	}

	@Test
	void theSecretKeyIsNeverPartOfASignedLink() {
		String url = this.storage.signedUrl("k", Duration.ofMinutes(1));
		assertTrue(!url.contains("not-a-real-secret"), url);
	}

}
