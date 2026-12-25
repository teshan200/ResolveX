package com.resolvex.tenant.billing;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * What the platform team may see of a company's subscription. {@code graceEndsAt} is set only while a payment is failing.
 * {@code charging} means PayHere still takes money every month.
 */
public record SubscriptionSummary(String planId, String planName, int outlets, BigDecimal amount, String status,
		Instant trialEndsAt, Instant pastDueSince, Instant graceEndsAt, int graceExtraDays, boolean charging) {

}
