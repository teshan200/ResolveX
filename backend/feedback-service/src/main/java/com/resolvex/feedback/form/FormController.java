package com.resolvex.feedback.form;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.resolvex.feedback.form.FormResponses.FormDetail;
import com.resolvex.feedback.form.FormResponses.FormList;
import com.resolvex.feedback.identity.Caller;

/** Feedback forms of the caller's company. Only tenant administrators reach this (see SecurityConfig). */
@RestController
@RequestMapping("/api/v1/forms")
class FormController {

	private final FormService service;

	FormController(FormService service) {
		this.service = service;
	}

	@GetMapping
	FormList list(@AuthenticationPrincipal Caller caller, @RequestParam(defaultValue = "All") String status,
			@RequestParam(required = false) String search, @RequestParam(required = false) String sort,
			@RequestParam(defaultValue = "asc") String direction) {
		return this.service.list(caller.tenantId(), status, search, sort, direction);
	}

	@GetMapping("/{id}")
	FormDetail get(@AuthenticationPrincipal Caller caller, @PathVariable String id) {
		return this.service.get(caller.tenantId(), id);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	FormDetail create(@AuthenticationPrincipal Caller caller, @RequestBody(required = false) FormRequests.Create request) {
		return this.service.create(caller.tenantId(), request);
	}

}
