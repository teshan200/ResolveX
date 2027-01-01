package com.resolvex.ticket.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Lets through only a caller that knows the shared internal key. Deliberately not a bean: it belongs to the /internal
 * filter chain alone. This is the one place to change if the services get their own Asgardeo tokens later.
 */
class InternalKeyFilter extends OncePerRequestFilter {

	static final String HEADER = "X-Internal-Key";

	private final byte[] key;

	InternalKeyFilter(String key) {
		this.key = key.getBytes(StandardCharsets.UTF_8);
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String sent = request.getHeader(HEADER);
		// With no key configured nothing is accepted. Compared in constant time.
		if (this.key.length > 0 && sent != null
				&& MessageDigest.isEqual(this.key, sent.getBytes(StandardCharsets.UTF_8))) {
			chain.doFilter(request, response);
			return;
		}
		response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		response.getWriter().write("{\"status\":401,\"message\":\"Authentication required\",\"errors\":{}}");
	}

}
