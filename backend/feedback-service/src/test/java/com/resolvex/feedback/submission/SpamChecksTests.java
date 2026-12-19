package com.resolvex.feedback.submission;

import static org.hamcrest.Matchers.matchesPattern;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.resolvex.feedback.form.FeedbackForm;
import com.resolvex.feedback.form.FeedbackFormRepository;
import com.resolvex.feedback.form.FormQuestion;
import com.resolvex.feedback.form.FormVersion;
import com.resolvex.feedback.form.FormVersionRepository;
import com.resolvex.feedback.qr.QrCode;
import com.resolvex.feedback.qr.QrCodeRepository;

/** The honeypot, too-fast and duplicate checks, switched on here (every other test runs with them off). */
@SpringBootTest(properties = { "resolvex.spam.min-fill-time=2s", "resolvex.spam.duplicate-window=10m" })
@AutoConfigureMockMvc
@Transactional
class SpamChecksTests {

	private static final UUID TENANT = UUID.randomUUID();

	private static final String RATING_5 = "[{\"questionId\":\"q1\",\"type\":\"rating\",\"value\":5}]";

	private static final String RATING_4 = "[{\"questionId\":\"q1\",\"type\":\"rating\",\"value\":4}]";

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

	private QrCode qr;

	private FormVersion live;

	private int keyCounter;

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

	private String payload(String answers, String website, Long fillMillis) {
		return "{\"versionId\":\"" + this.live.getId() + "\",\"answers\":" + answers
				+ ((website == null) ? "" : ",\"website\":\"" + website + "\"")
				+ ((fillMillis == null) ? "" : ",\"fillMillis\":" + fillMillis) + "}";
	}

	/** Each call is a new request with its own Idempotency-Key, like a second tap of the button. */
	private ResultActions send(String payload, String address) throws Exception {
		MockMultipartHttpServletRequestBuilder request = multipart(
				"/public/v1/qr/" + this.qr.getPublicCode() + "/submissions")
			.file(new MockMultipartFile("payload", "blob", "application/json", payload.getBytes(StandardCharsets.UTF_8)))
			.header("Idempotency-Key", "key-number-" + (++this.keyCounter));
		request.with((r) -> {
			r.setRemoteAddr(address);
			return r;
		});
		return this.mockMvc.perform(request);
	}

	private String trackingId(ResultActions result) throws Exception {
		String body = result.andReturn().getResponse().getContentAsString();
		return body.replaceAll(".*\"trackingId\":\"([^\"]+)\".*", "$1");
	}

	private int count() {
		return this.jdbc.queryForObject("SELECT count(*) FROM submissions WHERE tenant_id = ?", Integer.class, TENANT);
	}

	// ---- honeypot ----

	@Test
	void aFilledHiddenFieldIsToldItWorkedButNothingIsSaved() throws Exception {
		send(payload(RATING_5, "http://spam.example", 9000L), "10.0.0.1").andExpect(status().isCreated())
			.andExpect(jsonPath("$.trackingId", matchesPattern("^RX-[A-HJ-NP-Z2-9]{8}$")));
		assertEquals(0, count());
	}

	@Test
	void anEmptyHiddenFieldIsFine() throws Exception {
		send(payload(RATING_5, "", 9000L), "10.0.0.1").andExpect(status().isCreated());
		assertEquals(1, count());
	}

	// ---- too fast ----

	@Test
	void aFormSentTooSoonIsRefusedWithAMessage() throws Exception {
		send(payload(RATING_5, null, 300L), "10.0.0.1").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.form").value("That was very quick. Please check your answers and send again."));
		assertEquals(0, count());
	}

	@Test
	void aFormWithNoFillTimeCountsAsTooFast() throws Exception {
		send(payload(RATING_5, null, null), "10.0.0.1").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.form").exists());
		assertEquals(0, count());
	}

	@Test
	void aFormSentAfterAFewSecondsPasses() throws Exception {
		send(payload(RATING_5, null, 2000L), "10.0.0.1").andExpect(status().isCreated());
		assertEquals(1, count());
	}

	// ---- duplicates ----

	@Test
	void theSameAnswersSentAgainFromTheSameAddressGiveTheFirstCodeAndNoSecondRow() throws Exception {
		String first = trackingId(send(payload(RATING_5, null, 9000L), "10.0.0.1").andExpect(status().isCreated()));
		String again = trackingId(send(payload(RATING_5, null, 12000L), "10.0.0.1").andExpect(status().isCreated()));

		assertEquals(first, again);
		assertEquals(1, count());
	}

	@Test
	void differentAnswersFromTheSameAddressAreBothSaved() throws Exception {
		String first = trackingId(send(payload(RATING_5, null, 9000L), "10.0.0.1"));
		String second = trackingId(send(payload(RATING_4, null, 9000L), "10.0.0.1"));

		assertNotEquals(first, second);
		assertEquals(2, count());
	}

	@Test
	void sameAnswersFromAnotherAddressAreAnotherPerson() throws Exception {
		String first = trackingId(send(payload(RATING_5, null, 9000L), "10.0.0.1"));
		String second = trackingId(send(payload(RATING_5, null, 9000L), "10.0.0.2"));

		assertNotEquals(first, second);
		assertEquals(2, count());
	}

}
