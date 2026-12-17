package com.resolvex.feedback.storage;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.resolvex.feedback.common.ApiException;

import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

/**
 * Keeps files in one private AWS S3 bucket. What went wrong inside AWS is logged here and never sent to the
 * customer; they only learn that the upload could not be done right now.
 */
public class S3FileStorage implements FileStorage, AutoCloseable {

	private static final Logger log = LoggerFactory.getLogger(S3FileStorage.class);

	private final S3Client client;

	private final S3Presigner presigner;

	private final String bucket;

	public S3FileStorage(S3Client client, S3Presigner presigner, String bucket) {
		this.client = client;
		this.presigner = presigner;
		this.bucket = bucket;
	}

	@Override
	public void put(String key, byte[] content, String contentType) {
		try {
			this.client.putObject(PutObjectRequest.builder()
				.bucket(this.bucket)
				.key(key)
				.contentType(contentType)
				.contentLength((long) content.length)
				// A photo is only ever shown through a signed link, so nothing should cache it publicly.
				.cacheControl("private, max-age=0")
				.build(), RequestBody.fromBytes(content));
		}
		catch (SdkException ex) {
			log.error("Could not save a file to the storage bucket", ex);
			throw ApiException.serviceUnavailable("We could not save your photo right now. Please try again.");
		}
	}

	@Override
	public void delete(String key) {
		try {
			this.client.deleteObject(DeleteObjectRequest.builder().bucket(this.bucket).key(key).build());
		}
		catch (SdkException ex) {
			// A file left behind is harmless (the bucket is private), so this is only logged.
			log.warn("Could not remove a file from the storage bucket: {}", key, ex);
		}
	}

	@Override
	public String signedUrl(String key, Duration validFor) {
		try {
			return this.presigner
				.presignGetObject(GetObjectPresignRequest.builder()
					.signatureDuration(validFor)
					.getObjectRequest(GetObjectRequest.builder().bucket(this.bucket).key(key).build())
					.build())
				.url()
				.toString();
		}
		catch (SdkException ex) {
			log.error("Could not sign a link to a file in the storage bucket", ex);
			throw ApiException.serviceUnavailable("We could not open the photo right now. Please try again.");
		}
	}

	@Override
	public void close() {
		this.presigner.close();
		this.client.close();
	}

}
