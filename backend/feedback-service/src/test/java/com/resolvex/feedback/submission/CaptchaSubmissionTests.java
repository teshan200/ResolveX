package com.resolvex.feedback.submission;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.resolvex.feedback.captcha.CaptchaVerifier;
import com.resolvex.feedback.common.ApiException;
import com.resolvex.feedback.form.FeedbackForm;
import com.resolvex.feedback.form.FeedbackFormRepository;
import com.resolvex.feedback.form.FormQuestion;
import com.resolvex.feedback.form.FormVersion;
import com.resolvex.feedback.form.FormVersionRepository;
import com.resolvex.feedback.qr.QrCode;
import com.resolvex.feedback.qr.QrCodeRepository;

/** A submission is accepted only when the CAPTCHA check passes. The check itself is faked here. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CaptchaSubmissionTests {

	private static final UUID TENANT = UUID.randomUUID();

	private static final String RATING = "[{\"questionId\":\"q1\",\"type\":\"rating\",\"value\":5}]";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private FeedbackFormRepository forms;

	@Autowired
	private FormVersionRepository versions;

	@Autowired
	private QrCodeRepository codes;

	@Autowired
	private JdbcTemplate jdbc;

	@MockitoBean
	private CaptchaVerifier captcha;

	private QrCode qr;

	private FormVersion live;

	@BeforeEach
	void aLiveForm() {
		FeedbackForm form = this.forms.saveAndFlush(new FeedbackForm(UUID.randomUUID(), TENANT, Instant.now()));
		this.live = this.versions.saveAndFlush(FormVersion.draft(form.getId(), TENANT, 1, "Quick feedback",
				List.of(new FormQuestion("q1", "rating", "How was it?", true, List.of())), Instant.now()));
		this.live.publish(Instant.now());
		this.versions.saveAndFlush(this.live);
		String displayId = "QR-" + UUID.randomUUID().toString().substring(0, 8);
		this.qr = this.codes.saveAndFlush(new QrCode(UUID.randomUUID(), TENANT, displayId, "Door " + displayId,
				form.getId(), UUID.randomUUID(), "Colombo", "code-" + UUID.randomUUID().toString().replace("-", ""), "sub",
				"Ayesha", "Branch Manager", Instant.now()));
	}

	private ResultActions send(String answers, String token) throws Exception {
		String payload = "{\"versionId\":\"" + this.live.getId() + "\",\"answers\":" + answers
				+ ((token == null) ? "" : ",\"captchaToken\":\"" + token + "\"") + "}";
		return this.mockMvc.perform(multipart("/public/v1/qr/" + this.qr.getPublicCode() + "/submissions")
			.file(new MockMultipartFile("payload", "blob", "application/json", payload.getBytes(StandardCharsets.UTF_8)))
			.header("Idempotency-Key", "captcha-test-" + UUID.randomUUID()));
	}

	private int count() {
		return this.jdbc.queryForObject("SELECT count(*) FROM submissions WHERE tenant_id = ?", Integer.class, TENANT);
	}

	@Test
	void aSubmissionWithAGenuineTokenIsSavedAndTheTokenIsCheckedWithTheCustomersAddress() throws Exception {
		when(this.captcha.verify(eq("good-token"), any())).thenReturn(true);

		send(RATING, "good-token").andExpect(status().isCreated());

		assertEquals(1, count());
		verify(this.captcha).verify(eq("good-token"), eq("127.0.0.1"));
	}

	@Test
	void aSubmissionWithABadOrMissingTokenIsRefusedAndNothingIsSaved() throws Exception {
		when(this.captcha.verify(any(), any())).thenReturn(false);

		send(RATING, "bad-token").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.captcha").value("Please confirm you are not a robot and try again."));
		send(RATING, null).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.captcha").exists());

		assertEquals(0, count());
	}

	@Test
	void aMistakeInAnAnswerDoesNotUseUpTheToken() throws Exception {
		send("[{\"questionId\":\"q1\",\"type\":\"rating\",\"value\":9}]", "good-token")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.q1").exists());

		verify(this.captcha, never()).verify(any(), any());
	}

	@Test
	void whenTheCaptchaServiceIsDownTheSubmissionIsNotAccepted() throws Exception {
		when(this.captcha.verify(any(), any()))
			.thenThrow(ApiException.serviceUnavailable("We could not check that you are not a robot. Please try again."));

		send(RATING, "good-token").andExpect(status().isServiceUnavailable());

		assertEquals(0, count());
	}

	@Test
	void aRetryOfASavedSubmissionDoesNotAskForANewCheck() throws Exception {
		when(this.captcha.verify(any(), any())).thenReturn(true);
		String key = "captcha-retry-" + UUID.randomUUID();
		String payload = "{\"versionId\":\"" + this.live.getId() + "\",\"answers\":" + RATING
				+ ",\"captchaToken\":\"one-time\"}";
		for (int i = 0; i < 2; i++) {
			this.mockMvc.perform(multipart("/public/v1/qr/" + this.qr.getPublicCode() + "/submissions")
				.file(new MockMultipartFile("payload", "blob", "application/json",
						payload.getBytes(StandardCharsets.UTF_8)))
				.header("Idempotency-Key", key)).andExpect(status().isCreated());
		}

		assertEquals(1, count());
		verify(this.captcha, org.mockito.Mockito.times(1)).verify(any(), any());
	}

}
