package com.resolvex.feedback.identity;

import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.restclient.RestClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;

@Configuration
@EnableConfigurationProperties(TenantServiceProperties.class)
class IdentityConfig {

	@Bean
	Clock clock() {
		return Clock.systemUTC();
	}

	/** HTTP/1.1 and short timeouts: a slow or silent tenant-service must fail fast instead of hanging requests. */
	@Bean
	RestClientCustomizer tenantServiceHttpSettings() {
		HttpClient httpClient = HttpClient.newBuilder()
			.version(HttpClient.Version.HTTP_1_1)
			.connectTimeout(Duration.ofSeconds(3))
			.build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(Duration.ofSeconds(5));
		return (builder) -> builder.requestFactory(requestFactory);
	}

}
