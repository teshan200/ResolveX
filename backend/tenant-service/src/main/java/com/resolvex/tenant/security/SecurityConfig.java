package com.resolvex.tenant.security;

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
	SecurityFilterChain securityFilterChain(HttpSecurity http, TenantUserJwtConverter jwtConverter,
			RestSecurityHandlers handlers) throws Exception {
		http
			.cors(Customizer.withDefaults())
			.csrf((csrf) -> csrf.disable())
			.sessionManagement((sessions) -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.authorizeHttpRequests((requests) -> requests
				.requestMatchers("/actuator/health/**", "/actuator/health", "/actuator/info").permitAll()
				.requestMatchers(HttpMethod.POST, "/api/v1/tenants/register", "/api/v1/tenants/verify-email",
						"/api/v1/tenants/resend-verification").permitAll()
				.requestMatchers(HttpMethod.POST, "/api/v1/invitations/accept", "/api/v1/password-resets",
						"/api/v1/password-resets/confirm")
				.permitAll()
				// Called by PayHere, not by a signed-in person; the request is checked by its signature.
				.requestMatchers(HttpMethod.POST, "/public/v1/payhere/notify").permitAll()
				.requestMatchers("/api/v1/platform/**").hasRole("SUPER_ADMIN")
				.requestMatchers(HttpMethod.GET, "/api/v1/subscription/access")
				.hasAnyRole("TENANT_ADMIN", "BRANCH_MANAGER", "STAFF")
				.requestMatchers("/api/v1/subscription", "/api/v1/subscription/**").hasRole("TENANT_ADMIN")
				// A branch manager may only create the account of a new staff member (checked in EmployeeAccountService).
				.requestMatchers(HttpMethod.PUT, "/api/v1/employee-accounts/*").hasAnyRole("TENANT_ADMIN", "BRANCH_MANAGER")
				.requestMatchers("/api/v1/employee-accounts/**").hasRole("TENANT_ADMIN")
				.requestMatchers("/api/v1/closure-dates/**").hasRole("TENANT_ADMIN")
				.requestMatchers("/api/v1/working-schedule/**").hasRole("TENANT_ADMIN")
				.anyRequest().authenticated())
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
