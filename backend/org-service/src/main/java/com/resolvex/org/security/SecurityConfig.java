package com.resolvex.org.security;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableConfigurationProperties(AsgardeoProperties.class)
public class SecurityConfig {

	/**
	 * Calls from our own services, under /internal. They carry the shared internal key instead of a user's token,
	 * and that key opens nothing else.
	 */
	@Bean
	@Order(1)
	SecurityFilterChain internalFilterChain(HttpSecurity http, @Value("${resolvex.internal.api-key:}") String key)
			throws Exception {
		http
			.securityMatcher("/internal/**")
			.csrf((csrf) -> csrf.disable())
			.sessionManagement((sessions) -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			// The filter refuses every request without the key, so what gets past it is allowed.
			.addFilterBefore(new InternalKeyFilter(key), AuthorizationFilter.class)
			.authorizeHttpRequests((requests) -> requests.anyRequest().permitAll());
		return http.build();
	}

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, CallerJwtConverter jwtConverter,
			RestSecurityHandlers handlers) throws Exception {
		http
			.cors(Customizer.withDefaults())
			.csrf((csrf) -> csrf.disable())
			.sessionManagement((sessions) -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.authorizeHttpRequests((requests) -> requests
				.requestMatchers("/actuator/health/**", "/actuator/health", "/actuator/info").permitAll()
				// The platform team sees numbers about companies, never their branches themselves.
				.requestMatchers("/api/v1/platform/**").hasRole("SUPER_ADMIN")
				// A branch manager sees their own branch and its employees (the branch comes from who they are).
				.requestMatchers("/api/v1/my-branch", "/api/v1/my-branch/**").hasRole("BRANCH_MANAGER")
				// Staff read their own details and ask for their own break from the mobile app.
				.requestMatchers("/api/v1/my-break", "/api/v1/my-profile").hasRole("STAFF")
				// Only an onboarded (verified, active) tenant administrator may use the tenant dashboard API.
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
		cors.setAllowedHeaders(List.of("Authorization", "Content-Type"));
		cors.setMaxAge(3600L);
		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/**", cors);
		return source;
	}

}
