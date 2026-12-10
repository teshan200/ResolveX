package com.resolvex.tenant.invitation;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.resolvex.tenant.security.CurrentUser;

/**
 * Called by org-service, with the caller's own token, when employees are added, changed or removed. A branch manager
 * can only add one.
 */
@RestController
@RequestMapping("/api/v1/employee-accounts")
class EmployeeAccountController {

	private final EmployeeAccountService accounts;

	EmployeeAccountController(EmployeeAccountService accounts) {
		this.accounts = accounts;
	}

	/** {@code role} is BRANCH_MANAGER or STAFF. Answers whether an invitation was sent. */
	@PutMapping("/{employeeId}")
	SaveResult save(@AuthenticationPrincipal CurrentUser admin, @PathVariable UUID employeeId,
			@RequestBody SaveRequest request) {
		return new SaveResult(
				this.accounts.save(admin, employeeId, request.email(), request.name(), request.role()));
	}

	@DeleteMapping("/{employeeId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void remove(@AuthenticationPrincipal CurrentUser admin, @PathVariable UUID employeeId) {
		this.accounts.remove(admin, employeeId);
	}

	@PostMapping("/{employeeId}/invitation")
	@ResponseStatus(HttpStatus.ACCEPTED)
	void resend(@AuthenticationPrincipal CurrentUser admin, @PathVariable UUID employeeId) {
		this.accounts.resendInvitation(admin, employeeId);
	}

	record SaveRequest(String email, String name, String role) {
	}

	record SaveResult(boolean invited) {
	}

}
