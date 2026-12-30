package com.resolvex.feedback.submission;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.resolvex.feedback.captcha.CaptchaVerifier;
import com.resolvex.feedback.common.ApiException;
import com.resolvex.feedback.qr.QrService;
import com.resolvex.feedback.qr.QrService.SubmitTarget;
import com.resolvex.feedback.storage.FileStorage;
import com.resolvex.feedback.submission.AnswerRules.Checked;
import com.resolvex.feedback.submission.PhotoSanitizer.Clean;
import com.resolvex.feedback.submission.SubmissionRequests.Payload;
import com.resolvex.feedback.submission.SubmissionResponses.Receipt;
import com.resolvex.feedback.triage.Sentiment;
import com.resolvex.feedback.triage.SubmissionTriage;
import com.resolvex.feedback.triage.SubmissionTriageRepository;
import com.resolvex.feedback.triage.TriageService;

import tools.jackson.databind.json.JsonMapper;

/**
 * Saves what a customer submitted after scanning a QR code. There is no sign-in: the long random code in the QR link
 * is the permission, and the company and branch come from that code, never from the request.
 *
 * <p>
 * A retried request (same {@code Idempotency-Key} on the same QR code) gets the code of the submission it already
 * made, so a double tap or a bad connection never creates two submissions.
 *
 * <p>
 * Order of work, so that nothing half-finished is left behind: everything is checked first (the answers, then every
 * photo), then the photos are stored, then the rows are saved in one transaction. If saving fails, the stored photos
 * are removed again.
 */
@Service
public class SubmissionService {

	static final String FORM_CHANGED = "This form was updated. Please reload the page and try again.";

	static final String FILE_PART_PREFIX = "file:";

	/** The same key can come from a UUID or from the customer app's fallback for pages without one. */
	private static final Pattern KEY = Pattern.compile("^[A-Za-z0-9._:-]{8,100}$");

	private static final int MAX_TRIES = 5;

	/** One uploaded file part of the request: its part name ({@code file:<question id>}) and its bytes. */
	public record Upload(String partName, byte[] bytes) {
	}

	/** A photo that has been stored, ready to be written to the database. */
	private record Stored(UUID fileId, String questionId, String key, String contentType, long size) {
	}

	private final QrService qrCodes;

	private final SubmissionRepository submissions;

	private final SubmissionAnswerRepository answers;

	private final SubmissionFileRepository files;

	private final FileStorage storage;

	private final TransactionTemplate transaction;

	private final JsonMapper json;

	private final Clock clock;

	private final SpamProperties spam;

	private final DuplicateGuard duplicates;

	private final CaptchaVerifier captcha;

	private final SubmissionTriageRepository triages;

	private final TriageService triageService;

	public SubmissionService(SubmissionTriageRepository triages, TriageService triageService, QrService qrCodes, SubmissionRepository submissions, SubmissionAnswerRepository answers,
			SubmissionFileRepository files, FileStorage storage, PlatformTransactionManager transactionManager,
			JsonMapper json, Clock clock, SpamProperties spam, DuplicateGuard duplicates, CaptchaVerifier captcha) {
		this.triages = triages;
		this.triageService = triageService;
		this.captcha = captcha;
		this.spam = spam;
		this.duplicates = duplicates;
		this.qrCodes = qrCodes;
		this.submissions = submissions;
		this.answers = answers;
		this.files = files;
		this.storage = storage;
		this.transaction = new TransactionTemplate(transactionManager);
		this.json = json;
		this.clock = clock;
	}

	/**
	 * @param publicCode the code from the QR link
	 * @param idempotencyKey the random key the browser sent with this submission
	 * @param payload the form version and the answers
	 * @param uploads the photos, one file part per photo question
	 */
	public Receipt submit(String publicCode, String idempotencyKey, Payload payload, List<Upload> uploads,
			String clientAddress) {
		SubmitTarget target = this.qrCodes.submitTarget(publicCode);
		String key = checkKey(idempotencyKey);

		Optional<Submission> earlier = this.submissions.findByQrCodeIdAndIdempotencyKey(target.qrCodeId(), key);
		if (earlier.isPresent()) {
			return receiptFor(earlier.get());
		}

		if (payload != null && payload.website() != null && !payload.website().isBlank()) {
			// The hidden field was filled in, so a script sent this. It is told it worked (with a code that does not
			// exist), so it has nothing to learn from and no reason to change what it does.
			return new Receipt(TrackingCodes.next());
		}
		if (tooFast(payload)) {
			throw ApiException.badRequest("Please check your answers and send again",
					Map.of("form", "That was very quick. Please check your answers and send again."));
		}

		UUID versionId = parse((payload == null) ? null : payload.versionId());
		if (versionId == null) {
			throw ApiException.badRequest("Validation failed", Map.of("versionId", "The form version is missing"));
		}
		if (!versionId.equals(target.liveVersionId())) {
			// The customer opened an older version; answers to its questions might not fit the live one.
			throw ApiException.of(409, FORM_CHANGED, Map.of("versionId", FORM_CHANGED));
		}

		Map<String, Upload> photos = photosByQuestion(uploads);
		List<Checked> checked = AnswerRules.check(target.questions(), payload.answers(), photos.keySet());
		Map<String, Clean> cleaned = cleanPhotos(photos);

		String fingerprint = fingerprint(target, clientAddress, versionId, checked, cleaned);
		Optional<String> sameAnswers = this.duplicates.find(fingerprint);
		if (sameAnswers.isPresent()) {
			return this.submissions.findByTrackingCode(sameAnswers.get())
				.map(this::receiptFor)
				.orElseGet(() -> new Receipt(sameAnswers.get()));
		}

		// Last of the checks, and only once everything the customer can fix has passed: a token works only once, so
		// a mistake in an answer must not use it up. Cloudflare is asked once per submission.
		if (!this.captcha.verify(payload.captchaToken(), clientAddress)) {
			throw ApiException.badRequest("Please confirm you are not a robot",
					Map.of("captcha", "Please confirm you are not a robot and try again."));
		}

		UUID submissionId = UUID.randomUUID();
		List<Stored> stored = storePhotos(target, submissionId, cleaned);
		boolean saved = false;
		try {
			for (int attempt = 0; attempt < MAX_TRIES; attempt++) {
				String code = TrackingCodes.next();
				try {
					this.transaction.executeWithoutResult(
							(status) -> insert(target, submissionId, versionId, key, code, checked, stored));
					saved = true;
					this.duplicates.remember(fingerprint, code);
					// The feedback is safe by now. Classifying it never fails the customer's request.
					this.triageService.triage(submissionId);
					return receipt(submissionId, code);
				}
				catch (DataIntegrityViolationException ex) {
					// Either the same request arrived twice at the same moment (the other one won), or this tracking
					// code was already taken (about 1 in a trillion). In the second case, try a new code.
					Optional<Submission> raced = this.submissions.findByQrCodeIdAndIdempotencyKey(target.qrCodeId(), key);
					if (raced.isPresent()) {
						return receiptFor(raced.get());
					}
				}
			}
			throw ApiException.serviceUnavailable("We could not save your feedback. Please try again.");
		}
		finally {
			if (!saved) {
				stored.forEach((photo) -> this.storage.delete(photo.key()));
			}
		}
	}

	private Receipt receiptFor(Submission submission) {
		return receipt(submission.getId(), submission.getTrackingCode());
	}

	/**
	 * Praise gets no code. Anything else does, including a submission not classified yet: a complaint must never be
	 * left without one.
	 */
	private Receipt receipt(UUID submissionId, String trackingCode) {
		boolean praise = this.triages.findById(submissionId)
			.map((triage) -> triage.getSentiment() == Sentiment.PRAISE)
			.orElse(false);
		return new Receipt(praise ? null : trackingCode);
	}

	// ------------------------------------------------------------------------------------------------- spam

	/** True when the form was sent sooner than a person could fill it in. Off when the minimum is zero. */
	private boolean tooFast(Payload payload) {
		long minimum = this.spam.minFillTime().toMillis();
		if (minimum <= 0) {
			return false;
		}
		Long took = (payload == null) ? null : payload.fillMillis();
		return took == null || took < minimum;
	}

	/**
	 * A short code for "this address sent these answers (and these photos) to this QR code". Two sends with the same
	 * fingerprint are the same submission.
	 */
	private String fingerprint(SubmitTarget target, String clientAddress, UUID versionId, List<Checked> checked,
			Map<String, Clean> photos) {
		if (!this.duplicates.enabled()) {
			return "";
		}
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			update(digest, target.qrCodeId().toString());
			update(digest, clientAddress);
			update(digest, versionId.toString());
			checked.stream().sorted(Comparator.comparing(Checked::questionId)).forEach((answer) -> {
				update(digest, answer.questionId());
				update(digest, answer.type());
				update(digest, this.json.writeValueAsString(answer.value()));
				Clean photo = photos.get(answer.questionId());
				if (photo != null) {
					digest.update(photo.bytes());
				}
			});
			return HexFormat.of().formatHex(digest.digest());
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private static void update(MessageDigest digest, String part) {
		digest.update((part == null ? "" : part).getBytes(StandardCharsets.UTF_8));
		digest.update((byte) 0);
	}

	// ----------------------------------------------------------------------------------------------- photos

	/** The uploaded parts by question id. A part must be named {@code file:<question id>}, one per question. */
	private static Map<String, Upload> photosByQuestion(List<Upload> uploads) {
		Map<String, Upload> byQuestion = new LinkedHashMap<>();
		Map<String, String> errors = new LinkedHashMap<>();
		for (Upload upload : (uploads == null) ? List.<Upload>of() : uploads) {
			String name = upload.partName();
			String questionId = name.startsWith(FILE_PART_PREFIX) ? name.substring(FILE_PART_PREFIX.length()) : "";
			if (questionId.isBlank()) {
				errors.put(shorten(name), "Unexpected upload");
			}
			else if (byQuestion.putIfAbsent(questionId, upload) != null) {
				errors.put(FILE_PART_PREFIX + shorten(questionId), "Upload only one photo for each question");
			}
		}
		if (!errors.isEmpty()) {
			throw ApiException.badRequest("Please fix the highlighted answers", errors);
		}
		return byQuestion;
	}

	/** Checks and cleans every photo before anything is stored. */
	private static Map<String, Clean> cleanPhotos(Map<String, Upload> photos) {
		Map<String, Clean> cleaned = new LinkedHashMap<>();
		Map<String, String> errors = new LinkedHashMap<>();
		photos.forEach((questionId, upload) -> {
			try {
				cleaned.put(questionId, PhotoSanitizer.clean(upload.bytes()));
			}
			catch (PhotoSanitizer.Rejected ex) {
				errors.put(FILE_PART_PREFIX + shorten(questionId), ex.getMessage());
			}
		});
		if (!errors.isEmpty()) {
			throw ApiException.badRequest("Please fix the highlighted answers", errors);
		}
		return cleaned;
	}

	/** Stores the cleaned photos. If one fails, the ones already stored are removed and the failure is passed on. */
	private List<Stored> storePhotos(SubmitTarget target, UUID submissionId, Map<String, Clean> cleaned) {
		List<Stored> stored = new ArrayList<>();
		try {
			cleaned.forEach((questionId, photo) -> {
				UUID fileId = UUID.randomUUID();
				String path = "tenants/" + target.tenantId() + "/submissions/" + submissionId + "/" + fileId + "."
						+ photo.extension();
				this.storage.put(path, photo.bytes(), photo.contentType());
				stored.add(new Stored(fileId, questionId, path, photo.contentType(), photo.bytes().length));
			});
		}
		catch (RuntimeException ex) {
			stored.forEach((photo) -> this.storage.delete(photo.key()));
			throw ex;
		}
		return stored;
	}

	// ---------------------------------------------------------------------------------------------- database

	private void insert(SubmitTarget target, UUID submissionId, UUID versionId, String key, String trackingCode,
			List<Checked> checked, List<Stored> stored) {
		Submission submission = this.submissions.saveAndFlush(new Submission(submissionId, target.tenantId(),
				target.qrCodeId(), versionId, target.branchId(), trackingCode, key, this.clock.instant()));
		// Waiting to be classified, saved together with the submission so none is ever forgotten.
		this.triages.saveAndFlush(new SubmissionTriage(submission.getId(), target.tenantId(), this.clock.instant()));
		Map<String, Stored> photoByQuestion = new LinkedHashMap<>();
		stored.forEach((photo) -> photoByQuestion.put(photo.questionId(), photo));

		this.answers.saveAll(checked.stream().map((answer) -> {
			// A photo answer points at its file; every other answer holds its own value.
			Object value = "photo".equals(answer.type())
					? Map.of("fileId", photoByQuestion.get(answer.questionId()).fileId().toString()) : answer.value();
			return new SubmissionAnswer(UUID.randomUUID(), submission.getId(), target.tenantId(), answer.questionId(),
					answer.type(), this.json.writeValueAsString(value));
		}).toList());
		this.files.saveAll(stored.stream()
			.map((photo) -> new SubmissionFile(photo.fileId(), submission.getId(), target.tenantId(), photo.questionId(),
					photo.key(), photo.contentType(), photo.size(), this.clock.instant()))
			.toList());
		this.answers.flush();
		this.files.flush();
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

	/** Keeps a made-up name from filling the response with a long string. */
	private static String shorten(String text) {
		return (text.length() > 40) ? text.substring(0, 40) + "..." : text;
	}

}
