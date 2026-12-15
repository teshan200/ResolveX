package com.resolvex.feedback.submission;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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

/**
 * Submitting a form through the whole request path (real security setup, real database). A customer is not signed in,
 * so no token is sent. Each test rolls back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SubmissionApiTests {

	private static final UUID TENANT = UUID.randomUUID();

	private static final UUID BRANCH = UUID.randomUUID();

	private static final String KEY = "0b3c5d7e-1111-4222-8333-444455556666";

	private static final List<FormQuestion> QUESTIONS = List.of(
			new FormQuestion("q1", "rating", "How was your visit today?", true, List.of()),
			new FormQuestion("q2", "choice", "How did you dine?", true, List.of("Dine in", "Takeaway")),
			new FormQuestion("q3", "tiles", "Which area was the problem?", false, List.of("Food", "Service", "Cleanliness")),
			new FormQuestion("q4", "text", "Tell us more", false, List.of()),
			new FormQuestion("q5", "contact", "How can we reach you?", false, List.of()),
			new FormQuestion("s1", "section", "About you", false, List.of()));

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

	@BeforeEach
	void aLiveFormWithAQrCode() {
		FeedbackForm form = this.forms.saveAndFlush(new FeedbackForm(UUID.randomUUID(), TENANT, Instant.now()));
		this.live = this.versions
			.saveAndFlush(FormVersion.draft(form.getId(), TENANT, 1, "Guest feedback", QUESTIONS, Instant.now()));
		this.live.publish(Instant.now());
		this.versions.saveAndFlush(this.live);
		this.qr = this.codes.saveAndFlush(new QrCode(UUID.randomUUID(), TENANT, "QR-COL-0001", "Front door", form.getId(),
				BRANCH, "Colombo", "code-" + UUID.randomUUID().toString().replace("-", ""), "sub", "Ayesha",
				"Branch Manager", Instant.now()));
	}

	// ---- helpers ----

	private String payload(UUID versionId, String answersJson) {
		return "{\"versionId\":\"" + versionId + "\",\"answers\":" + answersJson + "}";
	}

	private static final String GOOD_ANSWERS = "[{\"questionId\":\"q1\",\"type\":\"rating\",\"value\":2},"
			+ "{\"questionId\":\"q2\",\"type\":\"choice\",\"value\":\"Dine in\"},"
			+ "{\"questionId\":\"q3\",\"type\":\"tiles\",\"value\":[\"Food\",\"Service\"]},"
			+ "{\"questionId\":\"q4\",\"type\":\"text\",\"value\":\"  The soup was cold  \"},"
			+ "{\"questionId\":\"q5\",\"type\":\"contact\",\"value\":{\"name\":\"Nimal\",\"contact\":\"nimal@example.com\"}}]";

	private ResultActions submit(String code, String key, String payloadJson, MockMultipartFile... files) throws Exception {
		MockMultipartHttpServletRequestBuilder request = multipart("/public/v1/qr/" + code + "/submissions")
			.file(new MockMultipartFile("payload", "blob", "application/json", payloadJson.getBytes(StandardCharsets.UTF_8)));
		for (MockMultipartFile file : files) {
			request.file(file);
		}
		if (key != null) {
			request.header("Idempotency-Key", key);
		}
		return this.mockMvc.perform(request);
	}

	private ResultActions submitAnswers(String answersJson) throws Exception {
		return submit(this.qr.getPublicCode(), KEY, payload(this.live.getId(), answersJson));
	}

	private int count(String table) {
		return this.jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE tenant_id = ?", Integer.class, TENANT);
	}

	// ---- a good submission ----

	@Test
	void aCustomerSubmitsWithoutSigningInAndGetsATrackingId() throws Exception {
		submit(this.qr.getPublicCode(), KEY, payload(this.live.getId(), GOOD_ANSWERS)).andExpect(status().isCreated())
			.andExpect(jsonPath("$.trackingId", matchesPattern("^RX-[A-HJ-NP-Z2-9]{8}$")));

		assertEquals(1, count("submissions"));
		assertEquals(5, count("submission_answers"));
		assertEquals(BRANCH, this.jdbc.queryForObject("SELECT branch_id FROM submissions WHERE tenant_id = ?", UUID.class, TENANT));
		assertEquals(this.live.getId(),
				this.jdbc.queryForObject("SELECT form_version_id FROM submissions WHERE tenant_id = ?", UUID.class, TENANT));
	}

	@Test
	void answersAreStoredAsCleanJson() throws Exception {
		submitAnswers(GOOD_ANSWERS).andExpect(status().isCreated());

		assertEquals("number", jsonType("q1"));
		assertEquals("string", jsonType("q2"));
		assertEquals("array", jsonType("q3"));
		assertEquals("The soup was cold", this.jdbc.queryForObject(
				"SELECT value #>> '{}' FROM submission_answers WHERE tenant_id = ? AND question_id = 'q4'", String.class, TENANT));
		assertEquals("nimal@example.com", this.jdbc.queryForObject(
				"SELECT value ->> 'contact' FROM submission_answers WHERE tenant_id = ? AND question_id = 'q5'", String.class,
				TENANT));
	}

	private String jsonType(String questionId) {
		return this.jdbc.queryForObject(
				"SELECT jsonb_typeof(value) FROM submission_answers WHERE tenant_id = ? AND question_id = ?", String.class,
				TENANT, questionId);
	}

	@Test
	void optionalQuestionsMayBeLeftOut() throws Exception {
		submitAnswers("[{\"questionId\":\"q1\",\"type\":\"rating\",\"value\":5},"
				+ "{\"questionId\":\"q2\",\"type\":\"choice\",\"value\":\"Takeaway\"},"
				+ "{\"questionId\":\"q3\",\"type\":\"tiles\",\"value\":[]},"
				+ "{\"questionId\":\"q4\",\"type\":\"text\",\"value\":\"   \"}]").andExpect(status().isCreated());
		assertEquals(2, count("submission_answers"));
	}

	@Test
	void everySubmissionGetsItsOwnTrackingId() throws Exception {
		String first = submitAnswers(GOOD_ANSWERS).andReturn().getResponse().getContentAsString();
		String second = submit(this.qr.getPublicCode(), "another-key-0001", payload(this.live.getId(), GOOD_ANSWERS))
			.andReturn()
			.getResponse()
			.getContentAsString();
		assertEquals(2, count("submissions"));
		org.junit.jupiter.api.Assertions.assertNotEquals(first, second);
	}

	// ---- retries ----

	@Test
	void aRetryWithTheSameKeyReturnsTheSameTrackingIdAndSavesNothingNew() throws Exception {
		String first = submitAnswers(GOOD_ANSWERS).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		String second = submitAnswers(GOOD_ANSWERS).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();

		assertEquals(first, second);
		assertEquals(1, count("submissions"));
		assertEquals(5, count("submission_answers"));
	}

	@Test
	void aRetryStillWorksAfterTheFormWasUpdated() throws Exception {
		String first = submitAnswers(GOOD_ANSWERS).andReturn().getResponse().getContentAsString();
		this.live.retire(Instant.now());
		this.versions.saveAndFlush(this.live);
		FormVersion next = this.versions
			.saveAndFlush(FormVersion.draft(this.live.getFormId(), TENANT, 2, "Guest feedback", QUESTIONS, Instant.now()));
		next.publish(Instant.now());
		this.versions.saveAndFlush(next);

		// The retry names the old version, but it is the same request, so it gets the same answer as before.
		String retry = submitAnswers(GOOD_ANSWERS).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		assertEquals(first, retry);
	}

	@Test
	void theIdempotencyKeyIsRequiredAndMustLookRight() throws Exception {
		submit(this.qr.getPublicCode(), null, payload(this.live.getId(), GOOD_ANSWERS)).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.idempotencyKey").exists());
		submit(this.qr.getPublicCode(), "short", payload(this.live.getId(), GOOD_ANSWERS)).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.idempotencyKey").exists());
		submit(this.qr.getPublicCode(), "has spaces and <tags> in it", payload(this.live.getId(), GOOD_ANSWERS))
			.andExpect(status().isBadRequest());
		assertEquals(0, count("submissions"));
	}

	// ---- the QR code and the form version ----

	@Test
	void anUnknownOrDisabledCodeIsNotAvailable() throws Exception {
		submit("no-such-code", KEY, payload(this.live.getId(), GOOD_ANSWERS)).andExpect(status().isNotFound())
			.andExpect(jsonPath("$.message").value("This QR code is not available"));

		this.qr.setEnabled(false, Instant.now());
		this.codes.saveAndFlush(this.qr);
		submitAnswers(GOOD_ANSWERS).andExpect(status().isNotFound());
		assertEquals(0, count("submissions"));
	}

	@Test
	void aVersionThatIsNoLongerLiveIsAConflict() throws Exception {
		this.live.retire(Instant.now());
		this.versions.saveAndFlush(this.live);
		FormVersion next = this.versions
			.saveAndFlush(FormVersion.draft(this.live.getFormId(), TENANT, 2, "Guest feedback", QUESTIONS, Instant.now()));
		next.publish(Instant.now());
		this.versions.saveAndFlush(next);

		submitAnswers(GOOD_ANSWERS).andExpect(status().isConflict())
			.andExpect(jsonPath("$.errors.versionId", containsString("updated")));
		submit(this.qr.getPublicCode(), KEY, payload(next.getId(), GOOD_ANSWERS)).andExpect(status().isCreated());
	}

	@Test
	void aMadeUpOrMissingVersionIsRejected() throws Exception {
		submit(this.qr.getPublicCode(), KEY, payload(UUID.randomUUID(), GOOD_ANSWERS)).andExpect(status().isConflict());
		submit(this.qr.getPublicCode(), KEY, "{\"versionId\":\"not-a-uuid\",\"answers\":" + GOOD_ANSWERS + "}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.versionId").exists());
		submit(this.qr.getPublicCode(), KEY, "{\"answers\":" + GOOD_ANSWERS + "}").andExpect(status().isBadRequest());
		assertEquals(0, count("submissions"));
	}

	// ---- checking the answers against the questions ----

	@Test
	void aRequiredQuestionMustBeAnswered() throws Exception {
		submitAnswers("[{\"questionId\":\"q4\",\"type\":\"text\",\"value\":\"Only this\"}]").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.q1").value("Please choose a rating"))
			.andExpect(jsonPath("$.errors.q2").value("Please choose an option"));
		assertEquals(0, count("submissions"));
	}

	@Test
	void aSubmissionWithNoAnswersIsRejected() throws Exception {
		submitAnswers("[]").andExpect(status().isBadRequest());
		submit(this.qr.getPublicCode(), KEY, "{\"versionId\":\"" + this.live.getId() + "\"}").andExpect(status().isBadRequest());
	}

	@Test
	void badValuesAreRejectedPerQuestion() throws Exception {
		submitAnswers("[{\"questionId\":\"q1\",\"type\":\"rating\",\"value\":6},"
				+ "{\"questionId\":\"q2\",\"type\":\"choice\",\"value\":\"Drive through\"},"
				+ "{\"questionId\":\"q3\",\"type\":\"tiles\",\"value\":[\"Food\",\"Food\"]},"
				+ "{\"questionId\":\"q4\",\"type\":\"text\",\"value\":\"" + "x".repeat(1001) + "\"},"
				+ "{\"questionId\":\"q5\",\"type\":\"contact\",\"value\":{\"name\":\"Nimal\",\"contact\":\"not a contact\"}}]")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.q1").value("Choose a rating from 1 to 5"))
			.andExpect(jsonPath("$.errors.q2").value("Choose one of the options"))
			.andExpect(jsonPath("$.errors.q3").value("Choose from the options"))
			.andExpect(jsonPath("$.errors.q4").value("Use 1000 characters or fewer"))
			.andExpect(jsonPath("$.errors.q5").value("Enter a valid phone number or email address"));
		assertEquals(0, count("submissions"));
	}

	@Test
	void ratingsMustBeWholeStarsAndTextMustBeText() throws Exception {
		submitAnswers("[{\"questionId\":\"q1\",\"type\":\"rating\",\"value\":3.5},"
				+ "{\"questionId\":\"q2\",\"type\":\"choice\",\"value\":\"Dine in\"},"
				+ "{\"questionId\":\"q4\",\"type\":\"text\",\"value\":42}]").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.q1").exists())
			.andExpect(jsonPath("$.errors.q4").value("Answer with text"));
	}

	@Test
	void aPhoneNumberIsAValidContact() throws Exception {
		submitAnswers("[{\"questionId\":\"q1\",\"type\":\"rating\",\"value\":4},"
				+ "{\"questionId\":\"q2\",\"type\":\"choice\",\"value\":\"Dine in\"},"
				+ "{\"questionId\":\"q5\",\"type\":\"contact\",\"value\":{\"name\":\"\",\"contact\":\"+94 77 123 4567\"}}]")
			.andExpect(status().isCreated());
	}

	@Test
	void theTypeMustMatchTheQuestionAndEachQuestionIsAnsweredOnce() throws Exception {
		submitAnswers("[{\"questionId\":\"q1\",\"type\":\"text\",\"value\":\"4\"},"
				+ "{\"questionId\":\"q2\",\"type\":\"choice\",\"value\":\"Dine in\"},"
				+ "{\"questionId\":\"q2\",\"type\":\"choice\",\"value\":\"Takeaway\"}]").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.q1").value("The answer does not match the question type"))
			.andExpect(jsonPath("$.errors.q2").value("This question was answered twice"));
	}

	@Test
	void unknownQuestionsAndSectionBreaksCannotBeAnswered() throws Exception {
		submitAnswers("[{\"questionId\":\"q1\",\"type\":\"rating\",\"value\":4},"
				+ "{\"questionId\":\"q2\",\"type\":\"choice\",\"value\":\"Dine in\"},"
				+ "{\"questionId\":\"nope\",\"type\":\"text\",\"value\":\"hi\"}]").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.answers").exists());
		submitAnswers("[{\"questionId\":\"q1\",\"type\":\"rating\",\"value\":4},"
				+ "{\"questionId\":\"q2\",\"type\":\"choice\",\"value\":\"Dine in\"},"
				+ "{\"questionId\":\"s1\",\"type\":\"section\",\"value\":\"x\"}]").andExpect(status().isBadRequest());
		assertEquals(0, count("submissions"));
	}

	@Test
	void photosAreNotAcceptedYet() throws Exception {
		submit(this.qr.getPublicCode(), KEY, payload(this.live.getId(), GOOD_ANSWERS),
				new MockMultipartFile("file:q4", "plate.jpg", "image/jpeg", new byte[] { 1, 2, 3 }))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors['file:q4']").value("Photo uploads are not available yet"));
		assertEquals(0, count("submissions"));
	}

	// ---- the browser ----

	@Test
	void theCustomerAppMayCallFromItsOriginWithTheIdempotencyKeyHeader() throws Exception {
		this.mockMvc
			.perform(options("/public/v1/qr/" + this.qr.getPublicCode() + "/submissions")
				.header("Origin", "http://localhost:5173")
				.header("Access-Control-Request-Method", "POST")
				.header("Access-Control-Request-Headers", "idempotency-key,content-type"))
			.andExpect(status().isOk())
			.andExpect(header().string("Access-Control-Allow-Headers", matchesPattern("(?i).*idempotency-key.*")));
	}

	@Test
	void openingTheFormStillWorksAndSubmittingIsNotCountedAsAScan() throws Exception {
		this.mockMvc.perform(get("/public/v1/qr/" + this.qr.getPublicCode())).andExpect(status().isOk());
		submitAnswers(GOOD_ANSWERS).andExpect(status().isCreated());
		assertEquals(1, this.jdbc.queryForObject("SELECT count(*) FROM qr_scans WHERE tenant_id = ?", Integer.class, TENANT));
	}

}
