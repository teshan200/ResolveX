package com.resolvex.feedback.triage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.ResourceAccessException;

import jakarta.persistence.EntityManager;

import com.resolvex.feedback.form.FeedbackForm;
import com.resolvex.feedback.form.FeedbackFormRepository;
import com.resolvex.feedback.form.FormQuestion;
import com.resolvex.feedback.form.FormVersion;
import com.resolvex.feedback.form.FormVersionRepository;
import com.resolvex.feedback.qr.QrCode;
import com.resolvex.feedback.qr.QrCodeRepository;
import com.resolvex.feedback.submission.Submission;
import com.resolvex.feedback.submission.SubmissionRepository;

/** Submitting a form with triage on: the real request path and database, with the other services faked. */
@SpringBootTest(properties = "resolvex.triage.internal-api-key=test-key")
@AutoConfigureMockMvc
@Transactional
class TriageSubmissionTests {

	private static final List<FormQuestion> QUESTIONS = List.of(
			new FormQuestion("q1", "rating", "How was your visit?", false, List.of()),
			new FormQuestion("q2", "text", "Tell us more", false, List.of()),
			new FormQuestion("q3", "contact", "How can we reach you?", false, List.of()));

	private static final String ANSWERS = """
			[{"questionId":"q1","type":"rating","value":2},
			 {"questionId":"q2","type":"text","value":"The waiter was rude"},
			 {"questionId":"q3","type":"contact","value":{"name":"Nimal","contact":"nimal@example.com"}}]""";

	private static final RoutingHierarchy HIERARCHY = new RoutingHierarchy(
			List.of(new RoutingHierarchy.Level(1, List.of("Waiter / Waitress")),
					new RoutingHierarchy.Level(2, List.of("Branch Manager"))),
			false);

	private final UUID tenant = UUID.randomUUID();

	private final UUID branch = UUID.randomUUID();

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private FeedbackFormRepository forms;

	@Autowired
	private FormVersionRepository versions;

	@Autowired
	private QrCodeRepository codes;

	@Autowired
	private SubmissionRepository submissions;

	@Autowired
	private SubmissionTriageRepository triages;

	@Autowired
	private SubmissionAssignmentRepository assignments;

	@Autowired
	private TriageService triageService;

	@Autowired
	private ComplaintTicketService ticketService;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private EntityManager entityManager;

	@MockitoBean
	private RoutingClient routing;

	@MockitoBean
	private AiTriageClient ai;

	@MockitoBean
	private TicketServiceClient tickets;

	private QrCode qr;

	private FormVersion live;

	@BeforeEach
	void aLiveFormWithAQrCode() {
		FeedbackForm form = this.forms.saveAndFlush(new FeedbackForm(UUID.randomUUID(), this.tenant, Instant.now()));
		this.live = this.versions.saveAndFlush(
				FormVersion.draft(form.getId(), this.tenant, 1, "Guest feedback", QUESTIONS, Instant.now()));
		this.live.publish(Instant.now());
		this.versions.saveAndFlush(this.live);
		this.qr = this.codes.saveAndFlush(new QrCode(UUID.randomUUID(), this.tenant, "QR-1", "Door", form.getId(),
				this.branch, "Colombo", "code-" + UUID.randomUUID().toString().replace("-", ""), "sub", "Ayesha",
				"Branch Manager", Instant.now()));
		when(this.routing.forBranch(this.tenant, this.branch)).thenReturn(HIERARCHY);
	}

	private Submission submit(String answers) throws Exception {
		String key = UUID.randomUUID().toString();
		String payload = "{\"versionId\":\"" + this.live.getId() + "\",\"answers\":" + answers + "}";
		this.mockMvc
			.perform(multipart("/public/v1/qr/" + this.qr.getPublicCode() + "/submissions")
				.file(new MockMultipartFile("payload", "blob", "application/json",
						payload.getBytes(StandardCharsets.UTF_8)))
				.header("Idempotency-Key", key))
			.andExpect(status().isCreated());
		return this.submissions.findByQrCodeIdAndIdempotencyKey(this.qr.getId(), key).orElseThrow();
	}

	private SubmissionTriage triageOf(Submission submission) {
		return this.triages.findBySubmissionIdAndTenantId(submission.getId(), this.tenant).orElseThrow();
	}

	@Test
	void aComplaintIsSavedWithItsAssignment() throws Exception {
		when(this.ai.classify(anyString(), anyList())).thenReturn(new TriageResult(Sentiment.COMPLAINT,
				"Branch Manager", 2, "Waiter / Waitress", false, Priority.HIGH, 0.8, false));

		Submission submission = submit(ANSWERS);

		SubmissionTriage triage = triageOf(submission);
		assertEquals(TriageStatus.DONE, triage.getStatus());
		assertEquals(Priority.HIGH, triage.getPriority());
		SubmissionAssignment assignment = this.assignments.findById(submission.getId()).orElseThrow();
		assertEquals("Branch Manager", assignment.getDesignation());
		assertEquals("Waiter / Waitress", assignment.getAccusedDesignation());
		assertTrue(assignment.isUnfilled());
	}

	@Test
	void contactDetailsAreNeverSentToTheModel() throws Exception {
		when(this.ai.classify(anyString(), anyList()))
			.thenReturn(new TriageResult(Sentiment.PRAISE, null, null, null, false, null, 0.9, false));

		submit(ANSWERS);

		ArgumentCaptor<String> sent = ArgumentCaptor.forClass(String.class);
		verify(this.ai).classify(sent.capture(), anyList());
		assertEquals("How was your visit?: 2 out of 5 stars\nTell us more: The waiter was rude", sent.getValue());
		assertFalse(sent.getValue().contains("Nimal"));
	}

	@Test
	void praiseHasNoAssignment() throws Exception {
		when(this.ai.classify(anyString(), anyList()))
			.thenReturn(new TriageResult(Sentiment.PRAISE, null, null, null, false, null, 0.9, false));

		Submission submission = submit(ANSWERS);

		assertEquals(Sentiment.PRAISE, triageOf(submission).getSentiment());
		assertTrue(this.assignments.findById(submission.getId()).isEmpty());
	}

	@Test
	void theFeedbackIsKeptWhenTheModelCannotAnswer() throws Exception {
		when(this.ai.classify(anyString(), anyList())).thenThrow(new TriageUnavailableException("down"));

		Submission submission = submit(ANSWERS);

		SubmissionTriage triage = triageOf(submission);
		assertEquals(TriageStatus.PENDING, triage.getStatus());
		assertEquals(1, triage.getAttempts());
	}

	@Test
	void contactDetailsAloneGoToTheBranchManagerWithoutAskingTheModel() throws Exception {
		Submission submission = submit("""
				[{"questionId":"q3","type":"contact","value":{"name":"Nimal","contact":"nimal@example.com"}}]""");

		verify(this.ai, never()).classify(any(), any());
		assertTrue(triageOf(submission).isNeedsReview());
		assertEquals("Branch Manager", this.assignments.findById(submission.getId()).orElseThrow().getDesignation());
	}

	@Test
	void lowStarsAloneAreAComplaintForTheBranchManager() throws Exception {
		Submission submission = submit("[{\"questionId\":\"q1\",\"type\":\"rating\",\"value\":3}]");

		verify(this.ai, never()).classify(any(), any());
		assertEquals(Sentiment.COMPLAINT, triageOf(submission).getSentiment());
		assertTrue(triageOf(submission).isNeedsReview());
		assertEquals("Branch Manager", this.assignments.findById(submission.getId()).orElseThrow().getDesignation());
	}

	@Test
	void highStarsAloneArePraise() throws Exception {
		Submission submission = submit("[{\"questionId\":\"q1\",\"type\":\"rating\",\"value\":4}]");

		verify(this.ai, never()).classify(any(), any());
		assertEquals(Sentiment.PRAISE, triageOf(submission).getSentiment());
		assertTrue(this.assignments.findById(submission.getId()).isEmpty());
	}

	@Test
	void aWrittenCommentIsReadByTheModelWhateverTheStars() throws Exception {
		when(this.ai.classify(anyString(), anyList()))
			.thenReturn(new TriageResult(Sentiment.PRAISE, null, null, null, false, null, 0.9, false));

		Submission submission = submit(ANSWERS);

		assertEquals(Sentiment.PRAISE, triageOf(submission).getSentiment());
	}

	@Test
	void aComplaintGetsATicketWithTheSameTrackingCode() throws Exception {
		when(this.ai.classify(anyString(), anyList())).thenReturn(new TriageResult(Sentiment.COMPLAINT,
				"Branch Manager", 2, "Waiter / Waitress", false, Priority.HIGH, 0.8, true));

		Submission submission = submit(ANSWERS);

		// No contact details: the customer's name and address stay here.
		verify(this.tickets, times(1)).create(this.tenant,
				new NewTicket(submission.getTrackingCode(), this.branch, "Colombo", "Door",
						"How was your visit?: 2 out of 5 stars\nTell us more: The waiter was rude", Priority.HIGH,
						"Branch Manager", 2, "Waiter / Waitress", false, true, 0.8, submission.getSubmittedAt()));
		assertNotNull(this.assignments.findById(submission.getId()).orElseThrow().getTicketCreatedAt());
	}

	@Test
	void aComplaintWithoutWordsGetsATicketAsWell() throws Exception {
		submit("""
				[{"questionId":"q3","type":"contact","value":{"name":"Nimal","contact":"nimal@example.com"}}]""");

		ArgumentCaptor<NewTicket> sent = ArgumentCaptor.forClass(NewTicket.class);
		verify(this.tickets).create(eq(this.tenant), sent.capture());
		assertEquals("", sent.getValue().description());
		assertEquals("Branch Manager", sent.getValue().designation());
	}

	@Test
	void praiseAndUnclassifiedFeedbackGetNoTicket() throws Exception {
		when(this.ai.classify(anyString(), anyList()))
			.thenReturn(new TriageResult(Sentiment.PRAISE, null, null, null, false, null, 0.9, false))
			.thenThrow(new TriageUnavailableException("down"));

		submit(ANSWERS);
		submit(ANSWERS);

		verify(this.tickets, never()).create(any(), any());
	}

	@Test
	void aTicketThatCannotBeCreatedNeverReachesTheCustomer() throws Exception {
		doThrow(new ResourceAccessException("down")).when(this.tickets).create(any(), any());

		Submission submission = submit("[{\"questionId\":\"q1\",\"type\":\"rating\",\"value\":2}]");

		assertEquals(TriageStatus.DONE, triageOf(submission).getStatus());
		SubmissionAssignment assignment = this.assignments.findById(submission.getId()).orElseThrow();
		assertNull(assignment.getTicketCreatedAt());
		assertEquals(1, assignment.getTicketAttempts());
		assertNotNull(assignment.getTicketNextAttemptAt());
	}

	private static final String LOW_STARS = "[{\"questionId\":\"q1\",\"type\":\"rating\",\"value\":2}]";

	/** Moves the next try of every ticket into the past. */
	private void ticketsAreDue() {
		this.entityManager.flush();
		this.jdbc.update("UPDATE submission_assignments SET ticket_next_attempt_at = now() - interval '1 second'"
				+ " WHERE ticket_created_at IS NULL AND tenant_id = ?", this.tenant);
		this.entityManager.clear();
	}

	@Test
	void aMissingTicketIsCreatedWhenTicketServiceIsBack() throws Exception {
		doThrow(new ResourceAccessException("down")).doNothing().when(this.tickets).create(any(), any());
		Submission submission = submit(LOW_STARS);

		this.ticketService.retryDue();
		verify(this.tickets, times(1)).create(any(), any());

		ticketsAreDue();
		this.ticketService.retryDue();
		this.ticketService.retryDue();

		verify(this.tickets, times(2)).create(any(), any());
		SubmissionAssignment assignment = this.assignments.findById(submission.getId()).orElseThrow();
		assertNotNull(assignment.getTicketCreatedAt());
		assertNull(assignment.getTicketNextAttemptAt());
	}

	@Test
	void whileTicketServiceIsDownOnlyOneComplaintIsTried() throws Exception {
		doThrow(new ResourceAccessException("down")).when(this.tickets).create(any(), any());
		submit(LOW_STARS);
		submit(LOW_STARS);
		ticketsAreDue();

		this.ticketService.retryDue();

		verify(this.tickets, times(3)).create(any(), any());
	}

	@Test
	void aRefusedComplaintDoesNotHoldUpTheOthers() throws Exception {
		doThrow(new IllegalStateException("refused")).when(this.tickets).create(any(), any());
		submit(LOW_STARS);
		submit(LOW_STARS);
		ticketsAreDue();

		this.ticketService.retryDue();

		verify(this.tickets, times(4)).create(any(), any());
	}

	/** Moves a waiting row's turn into the past, as if the time had gone by. */
	private void timePasses(Submission submission) {
		this.entityManager.flush();
		this.jdbc.update("UPDATE submission_triage SET next_attempt_at = now() - interval '1 second'"
				+ " WHERE submission_id = ?", submission.getId());
		this.entityManager.clear();
	}

	@Test
	void aWaitingSubmissionIsClassifiedWhenTheModelIsBack() throws Exception {
		when(this.ai.classify(anyString(), anyList())).thenThrow(new TriageUnavailableException("down"))
			.thenReturn(new TriageResult(Sentiment.COMPLAINT, "Waiter / Waitress", 1, null, false, Priority.MEDIUM,
					0.8, false));
		Submission submission = submit(ANSWERS);

		this.triageService.retryDue();
		assertEquals(TriageStatus.PENDING, triageOf(submission).getStatus(), "not its turn yet");

		timePasses(submission);
		this.triageService.retryDue();

		assertEquals(TriageStatus.DONE, triageOf(submission).getStatus());
		assertEquals("Waiter / Waitress",
				this.assignments.findById(submission.getId()).orElseThrow().getDesignation());
	}

	@Test
	void theWaitDoublesAndStopsAtAnHour() {
		assertEquals(Duration.ofMinutes(1), TriageService.waitAfter(0));
		assertEquals(Duration.ofMinutes(8), TriageService.waitAfter(3));
		assertEquals(Duration.ofHours(1), TriageService.waitAfter(50));
	}

	@Test
	void theFeedbackIsKeptWhenOrgServiceCannotAnswer() throws Exception {
		when(this.routing.forBranch(this.tenant, this.branch)).thenThrow(new TriageUnavailableException("down"));

		Submission submission = submit(ANSWERS);

		assertEquals(TriageStatus.PENDING, triageOf(submission).getStatus());
		verify(this.ai, never()).classify(any(), any());
		assertTrue(this.assignments.findById(submission.getId()).isEmpty());
	}

	@Test
	void anUnexpectedFailureNeverReachesTheCustomer() throws Exception {
		when(this.ai.classify(anyString(), anyList())).thenThrow(new IllegalStateException("something else"));

		Submission submission = submit(ANSWERS);

		assertEquals(TriageStatus.PENDING, triageOf(submission).getStatus());
	}

	@Test
	void aClassifiedSubmissionIsNotAskedAboutAgain() throws Exception {
		when(this.ai.classify(anyString(), anyList()))
			.thenReturn(new TriageResult(Sentiment.PRAISE, null, null, null, false, null, 0.9, false));
		Submission submission = submit(ANSWERS);

		this.triageService.triage(submission.getId());
		timePasses(submission);
		this.triageService.retryDue();

		verify(this.ai, times(1)).classify(anyString(), anyList());
	}

	/** Sends the same request twice with one key and returns what the customer is told the second time. */
	private ResultActions sendTwice(String key) throws Exception {
		String payload = "{\"versionId\":\"" + this.live.getId() + "\",\"answers\":" + ANSWERS + "}";
		ResultActions last = null;
		for (int i = 0; i < 2; i++) {
			last = this.mockMvc.perform(multipart("/public/v1/qr/" + this.qr.getPublicCode() + "/submissions")
				.file(new MockMultipartFile("payload", "blob", "application/json",
						payload.getBytes(StandardCharsets.UTF_8)))
				.header("Idempotency-Key", key));
		}
		return last;
	}

	@Test
	void praiseIsAnsweredWithoutATrackingCodeEvenOnARetry() throws Exception {
		when(this.ai.classify(anyString(), anyList()))
			.thenReturn(new TriageResult(Sentiment.PRAISE, null, null, null, false, null, 0.9, false));
		String key = UUID.randomUUID().toString();

		sendTwice(key).andExpect(status().isCreated()).andExpect(jsonPath("$.trackingId").doesNotExist());

		// The code is still kept.
		assertTrue(this.submissions.findByQrCodeIdAndIdempotencyKey(this.qr.getId(), key)
			.orElseThrow()
			.getTrackingCode()
			.startsWith("RX-"));
	}

	@Test
	void aComplaintIsAnsweredWithItsTrackingCode() throws Exception {
		when(this.ai.classify(anyString(), anyList())).thenReturn(new TriageResult(Sentiment.COMPLAINT,
				"Waiter / Waitress", 1, null, false, Priority.HIGH, 0.8, false));

		sendTwice(UUID.randomUUID().toString()).andExpect(jsonPath("$.trackingId").exists());
	}

	@Test
	void anUnclassifiedFeedbackStillGetsItsTrackingCode() throws Exception {
		when(this.ai.classify(anyString(), anyList())).thenThrow(new TriageUnavailableException("down"));

		sendTwice(UUID.randomUUID().toString()).andExpect(jsonPath("$.trackingId").exists());
	}

}
