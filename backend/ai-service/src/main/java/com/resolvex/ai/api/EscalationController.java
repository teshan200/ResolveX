package com.resolvex.ai.api;

import java.util.Map;

import com.resolvex.ai.common.ApiException;
import com.resolvex.ai.triage.Escalation;
import com.resolvex.ai.triage.EscalationService;
import com.resolvex.ai.triage.RoutingLevel;
import com.resolvex.ai.triage.TriageRequest;
import com.resolvex.ai.triage.TriageUnavailableException;

import jakarta.validation.Valid;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Internal: decides which role an overdue complaint moves up to. Nothing is stored here. */
@RestController
public class EscalationController {

	private static final Logger log = LoggerFactory.getLogger(EscalationController.class);

	private final EscalationService escalations;

	public EscalationController(EscalationService escalations) {
		this.escalations = escalations;
	}

	@PostMapping("/internal/v1/escalation")
	public Escalation escalate(@Valid @RequestBody EscalationBody body) {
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
			return this.escalations.escalate(request, body.fromDesignation(), body.fromLevel());
		}
		catch (TriageUnavailableException ex) {
			// The customer's words are never logged.
			log.warn("Escalation choice unavailable: {} ({})", ex.getMessage(),
					(ex.getCause() != null) ? ex.getCause().getClass().getSimpleName() : "no cause");
			throw ApiException.serviceUnavailable("The next role cannot be chosen right now");
		}
	}

}
