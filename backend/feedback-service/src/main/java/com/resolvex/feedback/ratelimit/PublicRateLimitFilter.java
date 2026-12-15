package com.resolvex.feedback.ratelimit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import com.resolvex.feedback.common.ApiError;
import com.resolvex.feedback.ratelimit.RateLimitProperties.Limit;
import com.resolvex.feedback.ratelimit.RateLimiter.Decision;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

/**
 * Limits how often one address, and one QR code, can open or submit a form. It only looks at the pages customers use
 * without signing in ({@code /public/v1/...}); everything else is unaffected.
 *
 * <p>
 * It runs after the security filters, so a refusal still carries the CORS headers and the browser can read the 429
 * (and its {@code Retry-After}) instead of seeing a network error. It also runs before the request body is read, so a
 * refused upload costs almost nothing. A request that is refused here is the answer the customer app turns into its
 * "too many requests" page.
 *
 * <p>
 * The address is the one the web server reports. Behind a trusted proxy or gateway, switch on
 * {@code server.forward-headers-strategy=native} so that is the customer's address rather than the proxy's. It is not
 * read from request headers here, because a customer could write anything in a header.
 */
public class PublicRateLimitFilter extends OncePerRequestFilter {

	private static final String PUBLIC = "/public/v1/";

	private static final Pattern SUBMIT = Pattern.compile("^/public/v1/qr/([^/]+)/submissions$");

	private static final int MAX_KEY_PART = 64;

	private final RateLimiter limiter;

	private final RateLimitProperties properties;

	private final JsonMapper json;

	public PublicRateLimitFilter(RateLimiter limiter, RateLimitProperties properties, JsonMapper json) {
		this.limiter = limiter;
		this.properties = properties;
		this.json = json;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		String method = request.getMethod();
		boolean counted = HttpMethod.GET.matches(method) || HttpMethod.POST.matches(method);
		return !counted || !request.getRequestURI().startsWith(PUBLIC);
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String address = request.getRemoteAddr();
		Matcher submit = SUBMIT.matcher(request.getRequestURI());

		Decision decision;
		if (HttpMethod.POST.matches(request.getMethod()) && submit.matches()) {
			decision = check("submit-ip:" + address, this.properties.submitPerIp());
			if (decision.allowed()) {
				decision = check("submit-qr:" + shorten(submit.group(1)), this.properties.submitPerQr());
			}
		}
		else if (HttpMethod.GET.matches(request.getMethod())) {
			decision = check("open-ip:" + address, this.properties.openPerIp());
		}
		else {
			chain.doFilter(request, response);
			return;
		}

		if (decision.allowed()) {
			chain.doFilter(request, response);
		}
		else {
			refuse(response, decision);
		}
	}

	private Decision check(String key, Limit limit) {
		return this.limiter.tryAcquire(key, limit.max(), limit.window());
	}

	private void refuse(HttpServletResponse response, Decision decision) throws IOException {
		long seconds = Math.max(1, (decision.retryAfter().toMillis() + 999) / 1000);
		long minutes = (seconds + 59) / 60;
		String wait = (seconds < 60) ? seconds + " seconds" : minutes + ((minutes == 1) ? " minute" : " minutes");
		response.setStatus(429);
		response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(seconds));
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		response.setCharacterEncoding(StandardCharsets.UTF_8.name());
		response.getWriter()
			.write(this.json.writeValueAsString(ApiError.of(429, "Too many requests. Please try again in " + wait + ".")));
	}

	/** A made-up code in the address must not create a huge key. */
	private static String shorten(String text) {
		return (text.length() > MAX_KEY_PART) ? text.substring(0, MAX_KEY_PART) : text;
	}

}
