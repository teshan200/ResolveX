package com.resolvex.tenant.billing;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One verified notification from PayHere. */
@Entity
@Table(name = "payments")
public class Payment {

	@Id
	private UUID id;

	@Column(name = "order_id", nullable = false)
	private UUID orderId;

	@Column(name = "payhere_payment_id", nullable = false, length = 64)
	private String payherePaymentId;

	@Column(name = "status_code", nullable = false)
	private int statusCode;

	@Column(name = "message_type", length = 40)
	private String messageType;

	@Column(nullable = false, precision = 12, scale = 2)
	private BigDecimal amount;

	@Column(nullable = false, length = 3)
	private String currency;

	@Column(name = "card_method", length = 20)
	private String cardMethod;

	@Column(name = "card_last4", length = 4)
	private String cardLast4;

	@Column(name = "card_expiry", length = 8)
	private String cardExpiry;

	@Column(name = "received_at", nullable = false)
	private Instant receivedAt;

	protected Payment() {
	}

	Payment(UUID orderId, String payherePaymentId, int statusCode, String messageType, BigDecimal amount,
			String currency, Instant receivedAt) {
		this.id = UUID.randomUUID();
		this.orderId = orderId;
		this.payherePaymentId = payherePaymentId;
		this.statusCode = statusCode;
		this.messageType = messageType;
		this.amount = amount;
		this.currency = currency;
		this.receivedAt = receivedAt;
	}

	/** PayHere sends a masked number such as ************1292. */
	void paidWith(String method, String maskedNumber, String expiry) {
		this.cardMethod = method == null || method.length() > 20 ? null : method;
		boolean endsInDigits = maskedNumber != null && maskedNumber.matches(".*\\d{4}");
		this.cardLast4 = endsInDigits ? maskedNumber.substring(maskedNumber.length() - 4) : null;
		this.cardExpiry = expiry == null || expiry.length() > 8 ? null : expiry;
	}

	String getCardMethod() {
		return this.cardMethod;
	}

	String getCardLast4() {
		return this.cardLast4;
	}

	String getCardExpiry() {
		return this.cardExpiry;
	}

	String getPayherePaymentId() {
		return this.payherePaymentId;
	}

	int getStatusCode() {
		return this.statusCode;
	}

	BigDecimal getAmount() {
		return this.amount;
	}

	Instant getReceivedAt() {
		return this.receivedAt;
	}

}
