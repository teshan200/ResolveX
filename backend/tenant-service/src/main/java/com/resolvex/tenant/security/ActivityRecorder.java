package com.resolvex.tenant.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.resolvex.tenant.user.TenantUserRepository;

/**
 * Keeps each person's "last activity". The other services ask /api/v1/me who their caller is, so using them
 * counts too. It is written at most once in five minutes per person, and a failure never breaks the request.
 */
@Configuration
class ActivityRecorder implements WebMvcConfigurer, HandlerInterceptor {

	static final Duration EVERY = Duration.ofMinutes(5);

	private static final Logger log = LoggerFactory.getLogger(ActivityRecorder.class);

	private final TenantUserRepository users;

	private final Clock clock;

	ActivityRecorder(TenantUserRepository users, Clock clock) {
		this.users = users;
		this.clock = clock;
	}

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		registry.addInterceptor(this).addPathPatterns("/api/**");
	}

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication != null && authentication.getPrincipal() instanceof CurrentUser user && user.enabled()) {
			try {
				Instant now = this.clock.instant();
				this.users.seen(user.subject(), now, now.minus(EVERY));
			}
			catch (RuntimeException ex) {
				log.warn("Could not record activity", ex);
			}
		}
		return true;
	}

}
