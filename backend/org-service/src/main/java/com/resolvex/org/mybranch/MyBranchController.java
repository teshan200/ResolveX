package com.resolvex.org.mybranch;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.resolvex.org.identity.Caller;

/** Which branch the signed-in branch manager runs. Only branch managers reach this (see SecurityConfig). */
@RestController
@RequestMapping("/api/v1/my-branch")
class MyBranchController {

	private final MyBranchService service;

	MyBranchController(MyBranchService service) {
		this.service = service;
	}

	@GetMapping
	MyBranch get(@AuthenticationPrincipal Caller caller) {
		return this.service.find(caller.tenantId(), caller.email());
	}

}
