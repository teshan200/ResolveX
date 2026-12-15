package com.resolvex.feedback.submission;

import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartHttpServletRequest;

import com.resolvex.feedback.submission.SubmissionRequests.Payload;
import com.resolvex.feedback.submission.SubmissionResponses.Receipt;

/**
 * The customer side: submitting a form. No sign-in (see SecurityConfig); the long random code in the QR link is the
 * permission. The request is multipart: a {@code payload} part with the JSON answers, and one {@code file:<question id>}
 * part for each photo.
 */
@RestController
@RequestMapping("/public/v1/qr")
class PublicSubmissionController {

	private static final String PAYLOAD = "payload";

	private final SubmissionService service;

	PublicSubmissionController(SubmissionService service) {
		this.service = service;
	}

	@PostMapping(path = "/{code}/submissions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	Receipt submit(@PathVariable String code, @RequestHeader(name = "Idempotency-Key", required = false) String key,
			@RequestPart(PAYLOAD) Payload payload, MultipartHttpServletRequest request) {
		Set<String> fileParts = request.getFileMap()
			.keySet()
			.stream()
			.filter((name) -> !PAYLOAD.equals(name))
			.collect(Collectors.toCollection(java.util.LinkedHashSet::new));
		return this.service.submit(code, key, payload, fileParts);
	}

}
