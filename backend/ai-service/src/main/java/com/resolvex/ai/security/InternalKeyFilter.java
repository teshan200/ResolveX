package com.resolvex.ai.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Only our own services may call this one: every request except the health check needs the shared internal key. This
 * is the one place to change if the services get their own Asgardeo tokens later.
 */
@Component
public class InternalKeyFilter extends OncePerRequestFilter {

	public static final String HEADER = "X-Internal-Key";

	private final byte[] key;

	public InternalKeyFilter(@Value("${internal.api-key}") String key) {
		if (key.isBlank()) {
			throw new IllegalStateException("INTERNAL_API_KEY is not set");
		}
		this.key = key.getBytes(StandardCharsets.UTF_8);
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		return "/actuator/health".equals(request.getRequestURI());
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String sent = request.getHeader(HEADER);
		// Compared in constant time, so the answer's timing says nothing about the key.
		if (sent != null && MessageDigest.isEqual(this.key, sent.getBytes(StandardCharsets.UTF_8))) {
			chain.doFilter(request, response);
			return;
		}
		response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		response.getWriter().write("{\"status\":401,\"message\":\"Authentication required\",\"errors\":{}}");
	}

}
