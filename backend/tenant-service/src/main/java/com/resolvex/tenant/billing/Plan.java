package com.resolvex.tenant.billing;

import java.math.BigDecimal;

/** The plans on sale, in LKR per month. The server alone decides what a company is charged. */
public enum Plan {

	BASIC("Basic", 10_000, 3, 0),
	PRO("Pro", 30_000, 15, 0),
	ENTERPRISE("Enterprise", 50_000, 25, 3_000);

	private final String label;

	private final int basePrice;

	private final int includedOutlets;

	private final int extraOutletPrice;

	Plan(String label, int basePrice, int includedOutlets, int extraOutletPrice) {
		this.label = label;
		this.basePrice = basePrice;
		this.includedOutlets = includedOutlets;
		this.extraOutletPrice = extraOutletPrice;
	}

	String label() {
		return this.label;
	}

	/** False when the plan has a fixed limit and the company has more outlets than that. */
	boolean holds(int outlets) {
		return this.extraOutletPrice > 0 || outlets <= this.includedOutlets;
	}

	BigDecimal monthlyPrice(int outlets) {
		int extra = Math.max(0, outlets - this.includedOutlets);
		return BigDecimal.valueOf(this.basePrice + (long) extra * this.extraOutletPrice).setScale(2);
	}

}
