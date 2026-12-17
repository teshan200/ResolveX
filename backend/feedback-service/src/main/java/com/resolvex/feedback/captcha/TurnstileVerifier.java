package com.resolvex.feedback.captcha;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.resolvex.feedback.common.ApiException;

/** Asks Cloudflare whether a Turnstile token is genuine. A token works once, so a replayed one is refused. */
public class TurnstileVerifier implements CaptchaVerifier {

	private static final Logger log = LoggerFactory.getLogger(TurnstileVerifier.class);

	/** Tokens are short; this stops a huge made-up string from being sent on to Cloudflare. */
	private static final int MAX_TOKEN_LENGTH = 2048;

	private record Answer(boolean success) {
	}

	private final RestClient client;

	private final String secretKey;

	public TurnstileVerifier(RestClient.Builder builder, CaptchaProperties properties) {
		this.client = builder.baseUrl(properties.verifyUrl()).build();
		this.secretKey = properties.secretKey();
	}

	@Override
	public boolean verify(String token, String clientAddress) {
		if (token == null || token.isBlank() || token.length() > MAX_TOKEN_LENGTH) {
			return false;
		}
		MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
		form.add("secret", this.secretKey);
		form.add("response", token);
		if (clientAddress != null && !clientAddress.isBlank()) {
			form.add("remoteip", clientAddress);
		}
		try {
			Answer answer = this.client.post()
				.contentType(MediaType.APPLICATION_FORM_URLENCODED)
				.body(form)
				.retrieve()
				.body(Answer.class);
			return answer != null && answer.success();
		}
		catch (RestClientException ex) {
			// Never log the token or the secret. Refusing is the safe choice: accepting without a check would let
			// anyone skip the CAPTCHA by making Cloudflare unreachable.
			log.warn("Could not reach the CAPTCHA service: {}", ex.getClass().getSimpleName());
			throw ApiException.serviceUnavailable("We could not check that you are not a robot. Please try again.");
		}
	}

}
