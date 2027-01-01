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
		return new AiTriageClient(builder.requestFactory(waitingUpTo(Duration.ofSeconds(10)))
			.baseUrl(properties.aiServiceUrl())
			.build(), properties.internalApiKey());
	}

	/** The customer is still waiting for their answer, so this must not take long. */
	@Bean
	TicketServiceClient ticketServiceClient(RestClient.Builder builder, TriageProperties properties) {
		return new TicketServiceClient(builder.requestFactory(waitingUpTo(Duration.ofSeconds(5)))
			.baseUrl(properties.ticketServiceUrl())
			.build(), properties.internalApiKey());
	}

	private static JdkClientHttpRequestFactory waitingUpTo(Duration readTimeout) {
		HttpClient httpClient = HttpClient.newBuilder()
			.version(HttpClient.Version.HTTP_1_1)
			.connectTimeout(Duration.ofSeconds(2))
			.build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(readTimeout);
		return requestFactory;
	}

}
