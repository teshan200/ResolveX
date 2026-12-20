package com.resolvex.tenant.billing;

import java.math.BigInteger;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

@Component
class PayHereSubscriptionsClient implements PayHereSubscriptions {

	private final PayHereProperties payHere;

	private final RestClient http = RestClient.create();

	PayHereSubscriptionsClient(PayHereProperties payHere) {
		this.payHere = payHere;
	}

	@Override
	public void cancel(String subscriptionId) {
		MultiValueMap<String, String> grant = new LinkedMultiValueMap<>();
		grant.add("grant_type", "client_credentials");
		Map<?, ?> token = this.http.post()
			.uri(this.payHere.apiUrl() + "/oauth/token")
			.headers((headers) -> headers.setBasicAuth(this.payHere.appId(), this.payHere.appSecret()))
			.contentType(MediaType.APPLICATION_FORM_URLENCODED)
			.body(grant)
			.retrieve()
			.body(Map.class);
		if (token == null || token.get("access_token") == null) {
			throw new IllegalStateException("PayHere gave no access token");
		}
		Map<?, ?> result = this.http.post()
			.uri(this.payHere.apiUrl() + "/subscription/cancel")
			.headers((headers) -> headers.setBearerAuth(token.get("access_token").toString()))
			.contentType(MediaType.APPLICATION_JSON)
			// PayHere's IDs are numbers, and are sent as numbers.
			.body(Map.of("subscription_id", new BigInteger(subscriptionId)))
			.retrieve()
			.body(Map.class);
		if (result == null || !"1".equals(String.valueOf(result.get("status")))) {
			throw new IllegalStateException(
					"PayHere refused the cancellation: " + (result == null ? "no answer" : result.get("msg")));
		}
	}

}
