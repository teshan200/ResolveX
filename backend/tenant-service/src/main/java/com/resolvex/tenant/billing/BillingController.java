package com.resolvex.tenant.billing;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.resolvex.tenant.coupon.CouponQuote;
import com.resolvex.tenant.security.CurrentUser;

@RestController
@EnableConfigurationProperties(PayHereProperties.class)
class BillingController {

	private final BillingService billing;

	BillingController(BillingService billing) {
		this.billing = billing;
	}

	@GetMapping("/api/v1/subscription")
	BillingService.SubscriptionView current(@AuthenticationPrincipal CurrentUser user) {
		return this.billing.current(user);
	}

	/** Every member of a company may ask this: it decides what the web app shows them. */
	@GetMapping("/api/v1/subscription/access")
	AccessDecision access(@AuthenticationPrincipal CurrentUser user) {
		return this.billing.access(user.tenantId());
	}

	@GetMapping("/api/v1/subscription/payments")
	List<BillingService.PaymentView> payments(@AuthenticationPrincipal CurrentUser user) {
		return this.billing.payments(user.tenantId());
	}

	@PostMapping("/api/v1/subscription/cancel")
	BillingService.SubscriptionView cancel(@AuthenticationPrincipal CurrentUser user) {
		return this.billing.cancel(user);
	}

	@PostMapping("/api/v1/subscription/coupon")
	CouponQuote coupon(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody CouponRequest request) {
		return this.billing.quote(user, plan(request.planId()), request.outlets(), request.code());
	}

	@PostMapping("/api/v1/subscription/trial")
	BillingService.SubscriptionView startTrial(@AuthenticationPrincipal CurrentUser user,
			@Valid @RequestBody TrialRequest request) {
		return this.billing.startTrial(user, plan(request.planId()), request.outlets());
	}

	@PostMapping("/api/v1/subscription/checkout")
	BillingService.Checkout checkout(@AuthenticationPrincipal CurrentUser user,
			@Valid @RequestBody CheckoutRequest request) {
		return this.billing.checkout(user, plan(request.planId()), request.outlets(), request.address(),
				request.city(), request.couponCode());
	}

	@PostMapping(path = "/public/v1/payhere/notify", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
	void notification(@RequestParam Map<String, String> params) {
		this.billing.notification(params);
	}

	private static Plan plan(String id) {
		return Plan.valueOf(id.toUpperCase(Locale.ROOT));
	}

	record CouponRequest(@NotBlank @Pattern(regexp = "basic|pro|enterprise", message = "Unknown plan") String planId,
			@Min(1) @Max(500) int outlets, @NotBlank(message = "Enter a code") @Size(max = 40) String code) {
	}

	record TrialRequest(@NotBlank @Pattern(regexp = "basic|pro|enterprise", message = "Unknown plan") String planId,
			@Min(1) @Max(500) int outlets) {
	}

	record CheckoutRequest(@NotBlank @Pattern(regexp = "basic|pro|enterprise", message = "Unknown plan") String planId,
			@Min(1) @Max(500) int outlets,
			@NotBlank(message = "Enter your billing address") @Size(max = 200) String address,
			@NotBlank(message = "Enter your city") @Size(max = 80) String city,
			@Size(max = 40) String couponCode) {
	}

}
