package com.resolvex.feedback.submission;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.resolvex.feedback.common.ApiException;
import com.resolvex.feedback.qr.QrService;
import com.resolvex.feedback.qr.QrService.SubmitTarget;
import com.resolvex.feedback.submission.AnswerRules.Checked;
import com.resolvex.feedback.submission.SubmissionRequests.Payload;
import com.resolvex.feedback.submission.SubmissionResponses.Receipt;

import tools.jackson.databind.json.JsonMapper;

/**
 * Saves what a customer submitted after scanning a QR code. There is no sign-in: the long random code in the QR link
 * is the permission, and the company and branch come from that code, never from the request.
 *
 * <p>
 * A retried request (same {@code Idempotency-Key} on the same QR code) gets the code of the submission it already
 * made, so a double tap or a bad connection never creates two submissions.
 */
@Service
public class SubmissionService {

	static final String FORM_CHANGED = "This form was updated. Please reload the page and try again.";

	/** The same key can come from a UUID or from the customer app's fallback for pages without one. */
	private static final Pattern KEY = Pattern.compile("^[A-Za-z0-9._:-]{8,100}$");

	private static final int MAX_TRIES = 5;

	private final QrService qrCodes;

	private final SubmissionRepository submissions;

	private final SubmissionAnswerRepository answers;

	private final TransactionTemplate transaction;

	private final JsonMapper json;

	private final Clock clock;

	public SubmissionService(QrService qrCodes, SubmissionRepository submissions, SubmissionAnswerRepository answers,
			PlatformTransactionManager transactionManager, JsonMapper json, Clock clock) {
		this.qrCodes = qrCodes;
		this.submissions = submissions;
		this.answers = answers;
		this.transaction = new TransactionTemplate(transactionManager);
		this.json = json;
		this.clock = clock;
	}

	/**
	 * @param publicCode the code from the QR link
	 * @param idempotencyKey the random key the browser sent with this submission
	 * @param payload the form version and the answers
	 * @param fileParts the names of the uploaded file parts (photos are added in a later step)
	 */
	public Receipt submit(String publicCode, String idempotencyKey, Payload payload, Set<String> fileParts) {
		SubmitTarget target = this.qrCodes.submitTarget(publicCode);
		String key = checkKey(idempotencyKey);

		Optional<Submission> earlier = this.submissions.findByQrCodeIdAndIdempotencyKey(target.qrCodeId(), key);
		if (earlier.isPresent()) {
			return new Receipt(earlier.get().getTrackingCode());
		}

		if (!fileParts.isEmpty()) {
			throw ApiException.badRequest("Please fix the highlighted answers",
					Map.of(fileParts.iterator().next(), "Photo uploads are not available yet"));
		}
		UUID versionId = parse((payload == null) ? null : payload.versionId());
		if (versionId == null) {
			throw ApiException.badRequest("Validation failed", Map.of("versionId", "The form version is missing"));
		}
		if (!versionId.equals(target.liveVersionId())) {
			// The customer opened an older version; answers to its questions might not fit the live one.
			throw ApiException.of(409, FORM_CHANGED, Map.of("versionId", FORM_CHANGED));
		}
		List<Checked> checked = AnswerRules.check(target.questions(), payload.answers());

		for (int attempt = 0; attempt < MAX_TRIES; attempt++) {
			String code = TrackingCodes.next();
			try {
				this.transaction.executeWithoutResult((status) -> insert(target, versionId, key, code, checked));
				return new Receipt(code);
			}
			catch (DataIntegrityViolationException ex) {
				// Either the same request arrived twice at the same moment (the other one won), or this tracking code
				// was already taken (about 1 in a trillion). In the second case, try a new code.
				Optional<Submission> raced = this.submissions.findByQrCodeIdAndIdempotencyKey(target.qrCodeId(), key);
				if (raced.isPresent()) {
					return new Receipt(raced.get().getTrackingCode());
				}
			}
		}
		throw ApiException.serviceUnavailable("We could not save your feedback. Please try again.");
	}

	private void insert(SubmitTarget target, UUID versionId, String key, String trackingCode, List<Checked> checked) {
		Submission submission = this.submissions.saveAndFlush(new Submission(UUID.randomUUID(), target.tenantId(),
				target.qrCodeId(), versionId, target.branchId(), trackingCode, key, this.clock.instant()));
		this.answers.saveAll(checked.stream()
			.map((answer) -> new SubmissionAnswer(UUID.randomUUID(), submission.getId(), target.tenantId(),
					answer.questionId(), answer.type(), this.json.writeValueAsString(answer.value())))
			.toList());
		this.answers.flush();
	}

	private static String checkKey(String key) {
		if (key == null || key.isBlank()) {
			throw ApiException.badRequest("Validation failed", Map.of("idempotencyKey", "The Idempotency-Key header is required"));
		}
		if (!KEY.matcher(key.strip()).matches()) {
			throw ApiException.badRequest("Validation failed",
					Map.of("idempotencyKey", "The Idempotency-Key must be 8 to 100 letters, digits or - _ . :"));
		}
		return key.strip();
	}

	private static UUID parse(String id) {
		try {
			return (id == null || id.isBlank()) ? null : UUID.fromString(id.strip());
		}
		catch (IllegalArgumentException ex) {
			return null;
		}
	}

}
