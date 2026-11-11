package com.resolvex.tenant.identity;

import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.restclient.RestClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;

@Configuration
@EnableConfigurationProperties(AsgardeoApiProperties.class)
class IdentityConfig {

	@Bean
	Clock clock() {
		return Clock.systemUTC();
	}

	/**
	 * How every call to Asgardeo is made. The JDK client prefers HTTP/2, and on some networks (found on the
	 * development laptop) the connection is closed before Asgardeo answers ("EOF reached while reading"), so
	 * registration failed even though Asgardeo was reachable. HTTP/1.1 works everywhere. The timeouts make a
	 * slow or silent Asgardeo fail quickly instead of holding the request open.
	 */
	@Bean
	RestClientCustomizer asgardeoHttpSettings() {
		HttpClient httpClient = HttpClient.newBuilder()
			.version(HttpClient.Version.HTTP_1_1)
			.connectTimeout(Duration.ofSeconds(5))
			.build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(Duration.ofSeconds(15));
		return (builder) -> builder.requestFactory(requestFactory);
	}

}
