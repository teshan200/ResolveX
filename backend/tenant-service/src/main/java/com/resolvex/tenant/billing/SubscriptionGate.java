package com.resolvex.tenant.billing;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.resolvex.tenant.common.ApiException;
import com.resolvex.tenant.security.CurrentUser;

/**
 * Refuses product features to a blocked company. Signing in, /me and billing stay open so they can pay, and
 * DELETE stays open so a company can always take away someone's access.
 */
@Configuration
class SubscriptionGate implements WebMvcConfigurer, HandlerInterceptor {

	private final BillingService billing;

	SubscriptionGate(BillingService billing) {
		this.billing = billing;
	}

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		registry.addInterceptor(this).addPathPatterns("/api/v1/employee-accounts/**", "/api/v1/closure-dates/**",
				"/api/v1/working-schedule/**");
	}

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (!HttpMethod.DELETE.matches(request.getMethod()) && authentication != null
				&& authentication.getPrincipal() instanceof CurrentUser user && user.registered()
				&& this.billing.access(user.tenantId()).level() == AccessDecision.Level.BLOCKED) {
			throw ApiException.paymentRequired("Your company's subscription is not active. Ask your administrator.");
		}
		return true;
	}

}
