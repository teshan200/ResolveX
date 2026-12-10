package com.resolvex.org.mybreak;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.resolvex.org.identity.Caller;

/** The signed-in staff member's break, for the mobile app. Only staff reach this (see SecurityConfig). */
@RestController
@RequestMapping("/api/v1/my-break")
class MyBreakController {

	private final MyBreakService service;

	MyBreakController(MyBreakService service) {
		this.service = service;
	}

	@GetMapping
	MyBreakService.MyBreak current(@AuthenticationPrincipal Caller caller) {
		return this.service.current(caller);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	MyBreakService.MyBreak request(@AuthenticationPrincipal Caller caller) {
		return this.service.request(caller);
	}

}
