package com.resolvex.tenant.platform;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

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

}
