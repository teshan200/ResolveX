package com.resolvex.feedback.submission;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;

import com.resolvex.feedback.common.ApiException;
import com.resolvex.feedback.submission.SubmissionRequests.Payload;
import com.resolvex.feedback.submission.SubmissionResponses.Receipt;
import com.resolvex.feedback.submission.SubmissionService.Upload;

/**
 * The customer side: submitting a form. No sign-in (see SecurityConfig); the long random code in the QR link is the
 * permission. The request is multipart: a {@code payload} part with the JSON answers, and one {@code file:<question id>}
 * part for each photo. The size of a file and of the whole request is limited in application.yml.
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
		List<Upload> uploads = new ArrayList<>();
		for (Map.Entry<String, List<MultipartFile>> part : request.getMultiFileMap().entrySet()) {
			if (PAYLOAD.equals(part.getKey())) {
				continue;
			}
			for (MultipartFile file : part.getValue()) {
				try {
					uploads.add(new Upload(part.getKey(), file.getBytes()));
				}
				catch (IOException ex) {
					throw ApiException.badRequest("Please fix the highlighted answers",
							Map.of(part.getKey(), "This file could not be read. Try again."));
				}
			}
		}
		return this.service.submit(code, key, payload, uploads, request.getRemoteAddr());
	}

}
