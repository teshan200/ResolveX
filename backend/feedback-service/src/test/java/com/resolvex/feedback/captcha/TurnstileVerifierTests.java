package com.resolvex.feedback.captcha;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.resolvex.feedback.common.ApiException;

class TurnstileVerifierTests {

	private static final String URL = "https://captcha.test/siteverify";

	private MockRestServiceServer server;

	private TurnstileVerifier verifier;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder();
		this.server = MockRestServiceServer.bindTo(builder).build();
		this.verifier = new TurnstileVerifier(builder, new CaptchaProperties("the-secret", URL));
	}

	@Test
	void aGenuineTokenIsAcceptedAndTheSecretTokenAndAddressAreSent() {
		this.server.expect(requestTo(URL))
			.andExpect(method(HttpMethod.POST))
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
			.andExpect(content().string(containsString("secret=the-secret")))
			.andExpect(content().string(containsString("response=good-token")))
			.andExpect(content().string(containsString("remoteip=203.0.113.9")))
			.andRespond(withSuccess("{\"success\":true,\"error-codes\":[],\"hostname\":\"x\"}", MediaType.APPLICATION_JSON));

		assertTrue(this.verifier.verify("good-token", "203.0.113.9"));
		this.server.verify();
	}

	@Test
	void aRefusedTokenIsRejected() {
		this.server.expect(requestTo(URL))
			.andRespond(withSuccess("{\"success\":false,\"error-codes\":[\"timeout-or-duplicate\"]}",
					MediaType.APPLICATION_JSON));

		assertFalse(this.verifier.verify("used-token", "203.0.113.9"));
	}

	@Test
	void aMissingBlankOrHugeTokenIsRejectedWithoutAskingCloudflare() {
		assertFalse(this.verifier.verify(null, "203.0.113.9"));
		assertFalse(this.verifier.verify("   ", "203.0.113.9"));
		assertFalse(this.verifier.verify("x".repeat(5000), "203.0.113.9"));
		this.server.verify(); // no request was expected, and none was made
	}

	@Test
	void theAddressIsLeftOutWhenUnknown() {
		this.server.expect(requestTo(URL))
			.andExpect(content().string(not(containsString("remoteip"))))
			.andRespond(withSuccess("{\"success\":true}", MediaType.APPLICATION_JSON));

		assertTrue(this.verifier.verify("good-token", null));
	}

	@Test
	void whenCloudflareCannotBeReachedTheSubmissionIsNotAcceptedUnchecked() {
		this.server.expect(requestTo(URL)).andRespond(withServerError());

		ApiException error = assertThrows(ApiException.class, () -> this.verifier.verify("good-token", "203.0.113.9"));

		assertEquals(503, error.status());
	}

	@Test
	void withoutASecretKeyTheCheckIsOff() {
		assertFalse(new CaptchaProperties("", null).enabled());
		assertFalse(new CaptchaProperties("   ", null).enabled());
		assertTrue(new CaptchaProperties("secret", null).enabled());
		assertEquals(CaptchaProperties.CLOUDFLARE_VERIFY_URL, new CaptchaProperties("secret", null).verifyUrl());
	}

}
