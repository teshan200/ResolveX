package com.resolvex.org.platform;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.resolvex.org.branch.BranchRepository;
import com.resolvex.org.common.ApiException;

/** How many branches each company has, for the super admin's list. Super admins only (see SecurityConfig). */
@RestController
class BranchCountController {

	private static final int MAX_COMPANIES = 100;

	private final BranchRepository branches;

	BranchCountController(BranchRepository branches) {
		this.branches = branches;
	}

	/** Every company asked about is in the answer, with 0 when it has no branches. */
	@GetMapping("/api/v1/platform/branch-counts")
	Map<UUID, Long> branchCounts(@RequestParam List<UUID> companyIds) {
		if (companyIds.size() > MAX_COMPANIES) {
			throw ApiException.badRequest("Ask for at most " + MAX_COMPANIES + " companies at a time.", Map.of());
		}
		Map<UUID, Long> counts = new LinkedHashMap<>();
		companyIds.forEach((id) -> counts.put(id, this.branches.countByTenantId(id)));
		return counts;
	}

}
