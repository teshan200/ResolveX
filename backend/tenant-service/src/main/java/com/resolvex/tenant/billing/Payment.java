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
