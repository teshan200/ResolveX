package com.resolvex.tenant.billing;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** The merchant secret signs checkout requests and proves notifications; it stays on the server. */
@ConfigurationProperties(prefix = "resolvex.payhere")
public record PayHereProperties(String merchantId, String merchantSecret, String checkoutUrl, String notifyUrl) {

	boolean configured() {
		return this.merchantId != null && !this.merchantId.isBlank() && this.merchantSecret != null
				&& !this.merchantSecret.isBlank();
	}

	@Override
	public String toString() {
		return "PayHereProperties[merchantId=" + this.merchantId + ", merchantSecret=<hidden>]";
	}

}
