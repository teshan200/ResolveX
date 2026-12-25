package com.resolvex.tenant.billing;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.resolvex.tenant.common.ApiException;
import com.resolvex.tenant.coupon.CouponCheck;
import com.resolvex.tenant.coupon.CouponQuote;
import com.resolvex.tenant.security.CurrentUser;
import com.resolvex.tenant.user.TenantUser;
import com.resolvex.tenant.user.TenantUserRepository;
import com.resolvex.tenant.verification.VerificationProperties;

/**
 * The company's plan. The 14-day trial is ours (no card needed); paying starts a monthly PayHere subscription.
 * Only a signed notification from PayHere can turn a subscription ACTIVE - never the browser.
 */
@Service
public class BillingService {

	private static final Logger log = LoggerFactory.getLogger(BillingService.class);

	static final Duration TRIAL = Duration.ofDays(14);

	private static final String CURRENCY = "LKR";

	private final SubscriptionRepository subscriptions;

	private final PaymentOrderRepository orders;

	private final PaymentRepository payments;

	private final TenantUserRepository users;

	private final PayHereProperties payHere;

	private final VerificationProperties web;

	private final Clock clock;

	private final PayHereSubscriptions payHereSubscriptions;

	private final CouponCheck coupons;

	public BillingService(SubscriptionRepository subscriptions, PaymentOrderRepository orders,
			PaymentRepository payments, TenantUserRepository users, PayHereProperties payHere,
			VerificationProperties web, Clock clock, PayHereSubscriptions payHereSubscriptions,
			CouponCheck coupons) {
		this.coupons = coupons;
		this.payHereSubscriptions = payHereSubscriptions;
		this.subscriptions = subscriptions;
		this.orders = orders;
		this.payments = payments;
		this.users = users;
		this.payHere = payHere;
		this.web = web;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public SubscriptionView current(CurrentUser user) {
		return view(user, this.subscriptions.findByTenantId(user.tenantId()).orElse(null));
	}

	@Transactional(readOnly = true)
	public AccessDecision access(UUID tenantId) {
		return AccessDecision.of(this.subscriptions.findByTenantId(tenantId).orElse(null), this.clock.instant());
	}

	@Transactional
	public SubscriptionView startTrial(CurrentUser user, Plan plan, int outlets) {
		checkFits(plan, outlets);
		if (this.subscriptions.findByTenantId(user.tenantId()).isPresent()) {
			throw ApiException.conflict("Your company has already started a plan.", "planId");
		}
		Instant now = this.clock.instant();
		Subscription trial = this.subscriptions
			.saveAndFlush(Subscription.trial(user.tenantId(), plan, outlets, now.plus(TRIAL), now));
		return view(user, trial);
	}

	@Transactional(readOnly = true)
	public List<PaymentView> payments(UUID tenantId) {
		return this.payments.findForTenant(tenantId)
			.stream()
			.map((payment) -> new PaymentView(payment.getPayherePaymentId(), payment.getReceivedAt(),
					payment.getAmount(), payment.getStatusCode() == 2 ? "PAID" : "FAILED", payment.getCardMethod(),
					payment.getCardLast4(), payment.getCardExpiry()))
			.toList();
	}

	/** What a coupon would take off the first payment of this plan. Nothing is charged or reserved. */
	@Transactional(readOnly = true)
	public CouponQuote quote(CurrentUser user, Plan plan, int outlets, String code) {
		checkFits(plan, outlets);
		checkNotPaying(user);
		return this.coupons.quote(code, user.tenantId(), plan.monthlyPrice(outlets), paidBefore(user.tenantId()));
	}

	private boolean paidBefore(UUID tenantId) {
		return this.payments.findForTenant(tenantId).stream().anyMatch((payment) -> payment.getStatusCode() == 2);
	}

	private void checkNotPaying(CurrentUser user) {
		this.subscriptions.findByTenantId(user.tenantId())
			.filter((found) -> found.getStatus() == SubscriptionStatus.ACTIVE)
			.ifPresent((found) -> {
				throw ApiException.conflict("Your company already has a paid subscription.", "planId");
			});
	}

	/** Stops future charges at PayHere first; nothing changes here unless PayHere confirms. */
	@Transactional
	public SubscriptionView cancel(CurrentUser user) {
		Subscription subscription = this.subscriptions.findByTenantId(user.tenantId())
			.filter(BillingService::cancellable)
			.orElseThrow(() -> ApiException.conflict("There is no paid subscription to cancel.", "subscription"));
		if (!this.payHere.apiConfigured()) {
			throw ApiException.serviceUnavailable("Cancelling is not set up yet. Please contact support.");
		}
		try {
			this.payHereSubscriptions.cancel(subscription.getPayhereSubscriptionId());
		}
		catch (RuntimeException ex) {
			log.error("Could not cancel PayHere subscription for company {}", user.tenantId(), ex);
			throw ApiException.serviceUnavailable("PayHere could not cancel the subscription. Please try again.");
		}
		subscription.changeStatus(SubscriptionStatus.CANCELLED, this.clock.instant());
		return view(user, subscription);
	}

	private static boolean cancellable(Subscription subscription) {
		return subscription.getPayhereSubscriptionId() != null
				&& (subscription.getStatus() == SubscriptionStatus.ACTIVE
						|| subscription.getStatus() == SubscriptionStatus.PAST_DUE);
	}

	/** A company that subscribes again must not keep being charged for the subscription it replaced. */
	private void cancelReplaced(String oldId) {
		try {
			if (!this.payHere.apiConfigured()) {
				throw new IllegalStateException("No PayHere API key");
			}
			this.payHereSubscriptions.cancel(oldId);
		}
		catch (RuntimeException ex) {
			log.error("Cancel PayHere subscription {} by hand: it was replaced but is still charging", oldId, ex);
		}
	}

	/** The fields the browser posts to PayHere's checkout page, where the card details are typed. */
	@Transactional
	public Checkout checkout(CurrentUser user, Plan plan, int outlets, String address, String city,
			String couponCode) {
		checkFits(plan, outlets);
		if (!this.payHere.configured()) {
			throw ApiException.serviceUnavailable("Online payment is not set up yet.");
		}
		checkNotPaying(user);
		TenantUser admin = this.users.findByAsgardeoSub(user.subject())
			.orElseThrow(() -> ApiException.notFound("Account not found"));
		PaymentOrder order = new PaymentOrder(user.tenantId(), plan, outlets, CURRENCY, this.clock.instant());
		CouponQuote quote = null;
		if (couponCode != null && !couponCode.isBlank()) {
			boolean paidBefore = paidBefore(user.tenantId());
			quote = this.coupons.quote(couponCode, user.tenantId(), order.getAmount(), paidBefore);
			order.discount(quote.couponId(), quote.discount(), admin.getEmail(), paidBefore);
		}
		order = this.orders.saveAndFlush(order);

		String orderId = order.getId().toString();
		String amount = order.getAmount().toPlainString();
		// PayHere signs what it charges first: the price less the coupon.
		String firstPayment = (quote == null) ? amount : quote.firstPayment().toPlainString();
		String base = this.web.frontendBaseUrl().replaceAll("/+$", "");
		String name = admin.getFullName().trim();
		int space = name.indexOf(' ');

		Map<String, String> fields = new LinkedHashMap<>();
		fields.put("merchant_id", this.payHere.merchantId());
		fields.put("return_url", base + "/onboarding-success?order=" + orderId);
		fields.put("cancel_url", base + "/choose-plan");
		fields.put("notify_url", this.payHere.notifyUrl());
		fields.put("order_id", orderId);
		fields.put("items", "ResolveX " + plan.label() + " plan (" + outlets + " outlets)");
		fields.put("currency", CURRENCY);
		fields.put("recurrence", "1 Month");
		fields.put("duration", "Forever");
		fields.put("amount", amount);
		if (quote != null) {
			fields.put("startup_fee", quote.discount().negate().toPlainString());
		}
		fields.put("first_name", space < 0 ? name : name.substring(0, space));
		fields.put("last_name", space < 0 ? name : name.substring(space + 1));
		fields.put("email", admin.getEmail());
		fields.put("phone", admin.getPhone() == null ? "0000000000" : admin.getPhone());
		fields.put("address", address.trim());
		fields.put("city", city.trim());
		fields.put("country", "Sri Lanka");
		fields.put("hash", PayHereSignature.checkout(this.payHere.merchantId(), orderId, firstPayment, CURRENCY,
				this.payHere.merchantSecret()));
		return new Checkout(this.payHere.checkoutUrl(), fields);
	}

	/** PayHere's server-to-server call. Anything not signed with our merchant secret is refused. */
	@Transactional
	public void notification(Map<String, String> params) {
		String merchantId = params.getOrDefault("merchant_id", "");
		String orderId = params.getOrDefault("order_id", "");
		String amount = params.getOrDefault("payhere_amount", "");
		String currency = params.getOrDefault("payhere_currency", "");
		String statusCode = params.getOrDefault("status_code", "");
		String signature = params.getOrDefault("md5sig", "").toUpperCase(Locale.ROOT);

		if (!this.payHere.configured() || !merchantId.equals(this.payHere.merchantId())
				|| !MessageDigest.isEqual(PayHereSignature
					.notification(merchantId, orderId, amount, currency, statusCode, this.payHere.merchantSecret())
					.getBytes(StandardCharsets.UTF_8), signature.getBytes(StandardCharsets.UTF_8))) {
			throw ApiException.forbidden("Invalid signature");
		}

		PaymentOrder order;
		BigDecimal paid;
		int status;
		try {
			order = this.orders.findById(UUID.fromString(orderId))
				.orElseThrow(() -> ApiException.notFound("Unknown order"));
			paid = new BigDecimal(amount);
			status = Integer.parseInt(statusCode);
		}
		catch (IllegalArgumentException ex) {
			throw ApiException.badRequest("Malformed notification", Map.of());
		}
		String paymentId = params.getOrDefault("payment_id", "");
		String messageType = params.get("message_type");
		// PayHere may send the same notification again.
		if (!paymentId.isBlank() && this.payments.existsByPayherePaymentIdAndStatusCode(paymentId, status)) {
			return;
		}
		// The coupon comes off the first payment only; every later month costs the full price.
		boolean later = (messageType != null && messageType.startsWith("RECURRING_"))
				|| this.payments.existsByOrderIdAndStatusCode(order.getId(), 2);
		BigDecimal expected = later ? order.getAmount() : order.getAmount().subtract(order.getDiscount());
		boolean short_ = later && status == 2 && paid.compareTo(order.getAmount()) < 0;
		if (!currency.equals(order.getCurrency()) || (paid.compareTo(expected) != 0 && !short_)) {
			log.warn("PayHere notification for order {} does not match the amount we asked for", orderId);
			throw ApiException.badRequest("Amount does not match the order", Map.of());
		}

		if (!paymentId.isBlank()) {
			Payment payment = new Payment(order.getId(), paymentId, status, messageType, paid, currency,
					this.clock.instant());
			payment.paidWith(params.get("method"), params.get("card_no"), params.get("card_expiry"));
			this.payments.save(payment);
		}
		if (short_) {
			underpaid(order, params.get("subscription_id"));
			return;
		}
		if (status == 2 && !later && order.getCouponId() != null) {
			this.coupons.redeem(order.getCouponId(), order.getTenantId(), order.getCouponEmail(),
					order.getPlan().name().toLowerCase(Locale.ROOT), order.wasPaidBefore(), order.getDiscount(),
					paymentId.isBlank() ? orderId : paymentId);
		}
		apply(order, status, messageType, params.get("subscription_id"), params.get("item_rec_date_next"));
	}

	/**
	 * A monthly charge below the price. PayHere's signature only covers the first payment, so someone can lower the
	 * monthly amount in their browser before paying. Such a subscription is ended.
	 */
	private void underpaid(PaymentOrder order, String payhereId) {
		log.error("Company {} paid less than the monthly price on PayHere subscription {}", order.getTenantId(),
				payhereId);
		this.subscriptions.findByTenantId(order.getTenantId())
			.filter((found) -> payhereId != null && payhereId.equals(found.getPayhereSubscriptionId()))
			.ifPresent((found) -> {
				found.revoke(this.clock.instant());
				cancelReplaced(payhereId);
			});
	}

	private void apply(PaymentOrder order, int status, String messageType, String payhereId, String nextDate) {
		Instant now = this.clock.instant();
		Subscription subscription = this.subscriptions.findByTenantId(order.getTenantId()).orElse(null);
		boolean stopped = "RECURRING_STOPPED".equals(messageType);

		if (status == 2 && !stopped) {
			if (subscription == null) {
				subscription = this.subscriptions.save(Subscription.paid(order.getTenantId(), order.getPlan(),
						order.getOutlets(), order.getAmount(), now));
			}
			String oldId = subscription.getPayhereSubscriptionId();
			boolean another = oldId != null && payhereId != null && !oldId.equals(payhereId);
			if (another) {
				// A late monthly charge of a replaced subscription must not take over the current one.
				if (!"AUTHORIZATION_SUCCESS".equals(messageType)) {
					return;
				}
				cancelReplaced(oldId);
			}
			subscription.activate(order.getPlan(), order.getOutlets(), order.getAmount(), payhereId,
					parseDate(nextDate), now);
			return;
		}
		// A failed or cancelled first attempt leaves a running trial alone.
		if (subscription == null || payhereId == null || !payhereId.equals(subscription.getPayhereSubscriptionId())) {
			return;
		}
		if (stopped) {
			subscription.changeStatus(SubscriptionStatus.CANCELLED, now);
		}
		else if (status == -2 || status == -3) {
			subscription.changeStatus(SubscriptionStatus.PAST_DUE, now);
		}
	}

	private static LocalDate parseDate(String value) {
		try {
			return (value == null || value.isBlank()) ? null : LocalDate.parse(value);
		}
		catch (DateTimeParseException ex) {
			return null;
		}
	}

	private static void checkFits(Plan plan, int outlets) {
		if (!plan.holds(outlets)) {
			throw ApiException.badRequest("This plan does not cover that many outlets",
					Map.of("outlets", "Choose a larger plan"));
		}
	}

	private SubscriptionView view(CurrentUser user, Subscription subscription) {
		if (subscription == null) {
			return new SubscriptionView("NONE", null, null, null, null, null, null, false, user.tenantName(),
					user.email(), user.tenantId());
		}
		boolean expired = subscription.getStatus() == SubscriptionStatus.TRIALING
				&& !this.clock.instant().isBefore(subscription.getTrialEndsAt());
		return new SubscriptionView(expired ? "TRIAL_EXPIRED" : subscription.getStatus().name(),
				subscription.getPlan().name().toLowerCase(Locale.ROOT), subscription.getOutlets(),
				subscription.getAmount(), subscription.getTrialEndsAt(), subscription.getNextPaymentOn(),
				subscription.getPaidUntil(), cancellable(subscription), user.tenantName(), user.email(), user.tenantId());
	}

	public record SubscriptionView(String status, String planId, Integer outlets, BigDecimal amount,
			Instant trialEndsAt, LocalDate nextPaymentOn, Instant paidUntil, boolean cancellable, String companyName,
			String email, UUID organizationId) {
	}

	public record PaymentView(String id, Instant date, BigDecimal amount, String status, String cardMethod,
			String cardLast4, String cardExpiry) {
	}

	public record Checkout(String action, Map<String, String> fields) {
	}

}
