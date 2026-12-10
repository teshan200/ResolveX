package com.resolvex.org.myprofile;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.resolvex.org.identity.Caller;

/** The signed-in staff member's own details, for the mobile app. Only staff reach this (see SecurityConfig). */
@RestController
@RequestMapping("/api/v1/my-profile")
class MyProfileController {

	private final MyProfileService service;

	MyProfileController(MyProfileService service) {
		this.service = service;
	}

	@GetMapping
	MyProfileService.MyProfile get(@AuthenticationPrincipal Caller caller) {
		return this.service.find(caller);
	}

}
