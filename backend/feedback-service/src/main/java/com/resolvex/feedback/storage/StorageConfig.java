package com.resolvex.feedback.storage;

import java.net.URI;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * Chooses where files are kept from the settings. A wrong or half-filled setting stops the service at start-up with a
 * clear message, rather than failing later when a customer uploads a photo.
 */
@Configuration
@EnableConfigurationProperties(StorageProperties.class)
class StorageConfig {

	@Bean
	FileStorage fileStorage(StorageProperties properties) {
		return create(properties);
	}

	static FileStorage create(StorageProperties properties) {
		if (!properties.hasBucket()) {
			return new UnconfiguredFileStorage();
		}
		if (!StorageProperties.notBlank(properties.region())) {
			throw new IllegalStateException("resolvex.storage.region (AWS_REGION) is required when a bucket is set");
		}
		Region region = Region.of(properties.region().strip());
		AwsCredentialsProvider credentials = credentials(properties);
		boolean customEndpoint = StorageProperties.notBlank(properties.endpoint());

		var client = S3Client.builder().region(region).credentialsProvider(credentials);
		var presigner = S3Presigner.builder().region(region).credentialsProvider(credentials);
		if (customEndpoint) {
			URI endpoint = URI.create(properties.endpoint().strip());
			client.endpointOverride(endpoint).forcePathStyle(true);
			presigner.endpointOverride(endpoint)
				.serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build());
		}
		return new S3FileStorage(client.build(), presigner.build(), properties.bucket().strip());
	}

	/**
	 * The access key and secret from the settings when both are given. When neither is, the AWS default lookup is
	 * used (environment, profile, or the role of the server), which is what production should use.
	 */
	private static AwsCredentialsProvider credentials(StorageProperties properties) {
		boolean hasKey = StorageProperties.notBlank(properties.accessKeyId());
		boolean hasSecret = StorageProperties.notBlank(properties.secretAccessKey());
		if (hasKey != hasSecret) {
			throw new IllegalStateException(
					"Set both resolvex.storage.access-key-id and resolvex.storage.secret-access-key, or neither");
		}
		if (hasKey) {
			return StaticCredentialsProvider
				.create(AwsBasicCredentials.create(properties.accessKeyId().strip(), properties.secretAccessKey().strip()));
		}
		return DefaultCredentialsProvider.builder().build();
	}

}
