package com.resolvex.feedback.security;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableConfigurationProperties(AsgardeoProperties.class)
public class SecurityConfig {

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, CallerJwtConverter jwtConverter,
			RestSecurityHandlers handlers) throws Exception {
		http
			.cors(Customizer.withDefaults())
			.csrf((csrf) -> csrf.disable())
			.sessionManagement((sessions) -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.authorizeHttpRequests((requests) -> requests
				.requestMatchers("/actuator/health/**", "/actuator/health", "/actuator/info").permitAll()
				// Customers open a form from its QR link without signing in; they may only read it.
				.requestMatchers(HttpMethod.GET, "/public/v1/**").permitAll()
				// ...and submit their answers the same way (protection against abuse is added separately).
				.requestMatchers(HttpMethod.POST, "/public/v1/qr/*/submissions").permitAll()
				// QR codes: only a branch manager generates one; tenant administrators and branch managers read and
				// enable or disable them (a branch manager only for their own branch, checked in QrService).
				.requestMatchers(HttpMethod.POST, "/api/v1/qr-codes").hasRole("BRANCH_MANAGER")
				.requestMatchers("/api/v1/qr-codes", "/api/v1/qr-codes/**").hasAnyRole("TENANT_ADMIN", "BRANCH_MANAGER")
				// Everything else is for an onboarded (verified, active) tenant administrator only.
				.requestMatchers("/api/v1/**").hasRole("TENANT_ADMIN")
				.anyRequest().denyAll())
			.exceptionHandling((errors) -> errors
				.authenticationEntryPoint(handlers)
				.accessDeniedHandler(handlers))
			.oauth2ResourceServer((resourceServer) -> resourceServer
				.jwt((jwt) -> jwt.jwtAuthenticationConverter(jwtConverter))
				.authenticationEntryPoint(handlers)
				.accessDeniedHandler(handlers));
		return http.build();
	}

	/** Verifies signatures with Asgardeo's published keys; the keys are downloaded on first use. */
	@Bean
	JwtDecoder jwtDecoder(AsgardeoProperties properties) {
		// Asgardeo access tokens have the header type "at+jwt" (RFC 9068), but Nimbus only accepts "JWT" by default.
		// So its type check is switched off here, and AsgardeoJwtValidators checks the type itself.
		NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(properties.jwksUri()).validateType(false).build();
		decoder.setJwtValidator(AsgardeoJwtValidators.create(properties));
		return decoder;
	}

	@Bean
	CorsConfigurationSource corsConfigurationSource(
			@Value("${resolvex.cors.allowed-origins}") List<String> allowedOrigins) {
		CorsConfiguration cors = new CorsConfiguration();
		cors.setAllowedOrigins(allowedOrigins);
		cors.setAllowedMethods(List.of(HttpMethod.GET.name(), HttpMethod.POST.name(), HttpMethod.PUT.name(),
				HttpMethod.PATCH.name(), HttpMethod.DELETE.name(), HttpMethod.OPTIONS.name()));
		cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key"));
		// Without this the customer app (another origin) cannot read how long to wait after a 429.
		cors.setExposedHeaders(List.of("Retry-After"));
		cors.setMaxAge(3600L);
		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/**", cors);
		return source;
	}

}
