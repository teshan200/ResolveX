package com.resolvex.ai.api;

import com.resolvex.ai.common.ApiException;
import com.resolvex.ai.triage.RoutingLevel;
import com.resolvex.ai.triage.Triage;
import com.resolvex.ai.triage.TriageRequest;
import com.resolvex.ai.triage.TriageService;
import com.resolvex.ai.triage.TriageUnavailableException;

import java.util.Map;

import jakarta.validation.Valid;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Internal: decides what one feedback is and who should get it. Nothing is stored here. */
@RestController
public class TriageController {

	private static final Logger log = LoggerFactory.getLogger(TriageController.class);

	private final TriageService triageService;

	public TriageController(TriageService triageService) {
		this.triageService = triageService;
	}

	@PostMapping("/internal/v1/triage")
	public Triage triage(@Valid @RequestBody TriageBody body) {
		TriageRequest request;
		try {
			request = new TriageRequest(body.text(),
					body.levels()
						.stream()
						.map((level) -> new RoutingLevel(level.level(), level.designations()))
						.toList());
		}
		catch (IllegalArgumentException ex) {
			throw ApiException.badRequest(ex.getMessage(), Map.of("levels", ex.getMessage()));
		}

		try {
			return this.triageService.triage(request);
		}
		catch (TriageUnavailableException ex) {
			// The customer's words are never logged.
			log.warn("Triage unavailable: {} ({})", ex.getMessage(),
					(ex.getCause() != null) ? ex.getCause().getClass().getSimpleName() : "no cause");
			throw ApiException.serviceUnavailable("The feedback cannot be classified right now");
		}
	}

}
