package com.resolvex.feedback.qr;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code customerWebBaseUrl} is the customer web app. A QR code opens {@code <base>/f/<public code>}. */
@ConfigurationProperties(prefix = "resolvex.qr")
public record QrProperties(String customerWebBaseUrl) {

	/** The address inside a QR code. */
	String scanUrl(String publicCode) {
		String base = this.customerWebBaseUrl.endsWith("/")
				? this.customerWebBaseUrl.substring(0, this.customerWebBaseUrl.length() - 1) : this.customerWebBaseUrl;
		return base + "/f/" + publicCode;
	}

}
