package com.resolvex.tenant.platform;

import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.resolvex.tenant.security.CurrentUser;

/** Super admins only; see SecurityConfig. */
@RestController
@RequestMapping("/api/v1/platform/companies")
class CompanyController {

	private static final int MAX_PAGE_SIZE = 100;

	private final CompanyService companies;

	CompanyController(CompanyService companies) {
		this.companies = companies;
	}

	@GetMapping
	CompanyPage list(@RequestParam(required = false) String search,
			@RequestParam(required = false) CompanyStatus status, @RequestParam(defaultValue = "1") int page,
			@RequestParam(defaultValue = "10") int size) {
		return this.companies.list(search, status, Math.max(1, page), Math.clamp(size, 1, MAX_PAGE_SIZE));
	}

	@GetMapping("/{id}")
	CompanyView get(@PathVariable UUID id) {
		return this.companies.get(id);
	}

	@PostMapping("/{id}/suspend")
	CompanyView suspend(@PathVariable UUID id, @Valid @RequestBody SuspendRequest request,
			@AuthenticationPrincipal CurrentUser user) {
		String reason = request.reason().strip();
		CompanyView company = this.companies.suspend(id, user.email(), reason);
		if (request.notifyAdmins()) {
			this.companies.notifyAdmins(company, reason);
		}
		return company;
	}

	@PostMapping("/{id}/reactivate")
	CompanyView reactivate(@PathVariable UUID id, @Valid @RequestBody ReactivateRequest request,
			@AuthenticationPrincipal CurrentUser user) {
		return this.companies.reactivate(id, user.email(), request.reason().strip());
	}

	@PostMapping("/{id}/extend-grace")
	CompanyView extendGrace(@PathVariable UUID id, @Valid @RequestBody ExtendGraceRequest request,
			@AuthenticationPrincipal CurrentUser user) {
		return this.companies.extendGrace(id, user.email(), request.days(), request.reason().strip());
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@PathVariable UUID id, @Valid @RequestBody DeleteRequest request,
			@AuthenticationPrincipal CurrentUser user) {
		this.companies.delete(id, user.email(), request.reason().strip());
	}

	record DeleteRequest(@NotBlank @Size(max = 500) String reason) {
	}

	record ExtendGraceRequest(@Min(1) @Max(30) int days, @NotBlank @Size(max = 500) String reason) {
	}

	record SuspendRequest(@NotBlank @Size(max = 500) String reason, boolean notifyAdmins) {
	}

	record ReactivateRequest(@NotBlank @Size(max = 500) String reason) {
	}

}
