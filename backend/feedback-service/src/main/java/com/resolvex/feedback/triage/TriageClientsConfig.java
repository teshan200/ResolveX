package com.resolvex.feedback.triage;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import com.resolvex.feedback.identity.OrgServiceProperties;

@Configuration
@EnableConfigurationProperties(TriageProperties.class)
class TriageClientsConfig {

	@Bean
	RoutingClient routingClient(RestClient.Builder builder, OrgServiceProperties orgService,
			TriageProperties properties) {
		return new RoutingClient(builder.baseUrl(orgService.baseUrl()).build(), properties.internalApiKey());
	}

	/** A model takes longer than a lookup, so this client waits longer than the others. */
	@Bean
	AiTriageClient aiTriageClient(RestClient.Builder builder, TriageProperties properties) {
		HttpClient httpClient = HttpClient.newBuilder()
			.version(HttpClient.Version.HTTP_1_1)
			.connectTimeout(Duration.ofSeconds(2))
			.build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(Duration.ofSeconds(10));
		return new AiTriageClient(builder.requestFactory(requestFactory).baseUrl(properties.aiServiceUrl()).build(),
				properties.internalApiKey());
	}

}
