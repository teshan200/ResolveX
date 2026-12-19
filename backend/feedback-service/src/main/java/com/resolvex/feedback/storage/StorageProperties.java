package com.resolvex.feedback.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings for the file storage (see {@code resolvex.storage} in application.yml).
 *
 * @param bucket the name of the private S3 bucket; empty means no photo storage
 * @param region the AWS region of the bucket, for example {@code ap-south-1}
 * @param accessKeyId the access key of the IAM user the service runs as; leave empty to use the server's own role
 * @param secretAccessKey the secret of that access key. It is a secret: only in {@code .env} or the environment
 * @param endpoint only to use another S3-compatible store (for example a local test one); normally empty
 */
@ConfigurationProperties(prefix = "resolvex.storage")
public record StorageProperties(String bucket, String region, String accessKeyId, String secretAccessKey,
		String endpoint) {

	boolean hasBucket() {
		return notBlank(this.bucket);
	}

	static boolean notBlank(String value) {
		return value != null && !value.isBlank();
	}

}
