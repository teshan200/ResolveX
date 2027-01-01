package com.resolvex.ticket.ai;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
class AiServiceConfig {

	/** A model takes longer than a lookup, so this client waits longer than the others. */
	@Bean
	AiServiceClient aiServiceClient(RestClient.Builder builder,
			@Value("${resolvex.ai-service.base-url}") String baseUrl,
			@Value("${resolvex.internal.api-key}") String internalApiKey) {
		HttpClient httpClient = HttpClient.newBuilder()
			.version(HttpClient.Version.HTTP_1_1)
			.connectTimeout(Duration.ofSeconds(2))
			.build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(Duration.ofSeconds(10));
		return new AiServiceClient(builder.requestFactory(requestFactory).baseUrl(baseUrl).build(), internalApiKey);
	}

}
