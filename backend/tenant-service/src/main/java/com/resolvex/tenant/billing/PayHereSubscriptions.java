package com.resolvex.tenant.billing;

/** PayHere's Subscription Manager API. */
interface PayHereSubscriptions {

	/** Stops future charges. Throws if PayHere did not confirm it. */
	void cancel(String subscriptionId);

}
