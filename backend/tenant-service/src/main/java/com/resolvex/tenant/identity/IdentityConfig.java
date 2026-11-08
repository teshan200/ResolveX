package com.resolvex.tenant.identity;

import java.time.Clock;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(AsgardeoApiProperties.class)
class IdentityConfig {

	@Bean
	Clock clock() {
		return Clock.systemUTC();
	}

}
