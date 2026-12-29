package com.resolvex.tenant.billing;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class PaymentCardTests {

	@Test
	void onlyTheLastFourDigitsOfTheCardAreKept() {
		Payment payment = new Payment(UUID.randomUUID(), "1", 2, null, BigDecimal.TEN, "LKR", Instant.now());

		payment.paidWith("VISA", "************1292", "12/28");

		assertThat(payment.getCardLast4()).isEqualTo("1292");
		assertThat(payment.getCardMethod()).isEqualTo("VISA");
	}

}
