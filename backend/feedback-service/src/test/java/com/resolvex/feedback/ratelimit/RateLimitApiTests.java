package com.resolvex.feedback.ratelimit;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** The limits are switched on here with small numbers; every other test runs with them off. */
@SpringBootTest(properties = { "resolvex.rate-limit.enabled=true", "resolvex.rate-limit.submit-per-ip.max=2",
		"resolvex.rate-limit.submit-per-ip.window=10m", "resolvex.rate-limit.submit-per-qr.max=3",
		"resolvex.rate-limit.submit-per-qr.window=10m", "resolvex.rate-limit.open-per-ip.max=2",
		"resolvex.rate-limit.open-per-ip.window=1m" })
@AutoConfigureMockMvc
class RateLimitApiTests {

	@Autowired
	private MockMvc mvc;

	private ResultActions open(String code, String address) throws Exception {
		return this.mvc.perform(get("/public/v1/qr/" + code).with((request) -> {
			request.setRemoteAddr(address);
			return request;
		}));
	}

	private ResultActions submit(String code, String address) throws Exception {
		return this.mvc.perform(multipart("/public/v1/qr/" + code + "/submissions")
			.file(new MockMultipartFile("payload", "", "application/json", "{}".getBytes()))
			.header("Idempotency-Key", "key-" + System.nanoTime())
			.with((request) -> {
				request.setRemoteAddr(address);
				return request;
			}));
	}

	@Test
	void openingFormsIsLimitedPerAddressAndSaysWhenToRetry() throws Exception {
		open("any-code", "10.1.0.1").andExpect(status().isNotFound());
		open("any-code", "10.1.0.1").andExpect(status().isNotFound());

		open("any-code", "10.1.0.1").andExpect(status().isTooManyRequests())
			.andExpect(header().exists("Retry-After"))
			.andExpect(jsonPath("$.status").value(429))
			.andExpect(jsonPath("$.message").value(containsString("Too many requests")));

		// Someone else on another address is not affected.
		open("any-code", "10.1.0.2").andExpect(status().isNotFound());
	}

	@Test
	void theCustomerAppCanReadHowLongToWait() throws Exception {
		for (int i = 0; i < 3; i++) {
			this.mvc.perform(get("/public/v1/qr/any-code").header("Origin", "http://localhost:5173").with((request) -> {
				request.setRemoteAddr("10.5.0.1");
				return request;
			}))
				.andExpect(i < 2 ? status().isNotFound() : status().isTooManyRequests())
				.andExpect(i < 2 ? header().doesNotExist("X-None")
						: header().string("Access-Control-Expose-Headers", containsString("Retry-After")));
		}
	}

	@Test
	void submittingIsLimitedPerAddress() throws Exception {
		submit("code-a", "10.2.0.1").andExpect(status().is4xxClientError());
		submit("code-b", "10.2.0.1").andExpect(status().is4xxClientError());

		submit("code-c", "10.2.0.1").andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
		submit("code-c", "10.2.0.2").andExpect(status().isNotFound());
	}

	@Test
	void submittingIsLimitedPerQrCodeWhoeverSendsIt() throws Exception {
		for (int i = 1; i <= 3; i++) {
			submit("busy-code", "10.3.0." + i).andExpect(status().isNotFound());
		}

		submit("busy-code", "10.3.0.9").andExpect(status().isTooManyRequests());
		submit("quiet-code", "10.3.0.9").andExpect(status().isNotFound());
	}

	@Test
	void pagesOutsideThePublicApiAreNeverLimited() throws Exception {
		for (int i = 0; i < 6; i++) {
			int status = this.mvc.perform(get("/api/v1/forms").with((request) -> {
				request.setRemoteAddr("10.4.0.1");
				return request;
			})).andReturn().getResponse().getStatus();
			assertNotEquals(429, status);
		}
	}

}
