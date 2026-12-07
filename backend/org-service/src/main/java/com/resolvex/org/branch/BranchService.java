package com.resolvex.org.branch;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.resolvex.org.branch.BranchResponses.BranchDetail;
import com.resolvex.org.branch.BranchResponses.BranchList;
import com.resolvex.org.branch.BranchResponses.BranchRow;
import com.resolvex.org.branch.BranchResponses.BranchView;
import com.resolvex.org.branch.BranchResponses.Counts;
import com.resolvex.org.branch.BranchResponses.Detail;
import com.resolvex.org.common.ApiException;
import com.resolvex.org.employee.EmployeeResponses.EmployeeView;
import com.resolvex.org.employee.EmployeeService;

import jakarta.persistence.criteria.Predicate;

/**
 * Branches of one tenant. The tenant always comes from the verified caller, never from the request, and every
 * lookup is limited to it, so one company can never read or change another company's branches.
 */
@Service
public class BranchService {

	private static final String NAME_TAKEN = "A branch with this name already exists.";

	private static final String NOT_FOUND = "Branch not found";

	private static final int MAX_PAGE_SIZE = 100;

	private final BranchRepository branches;

	private final EmployeeService employees;

	private final Clock clock;

	public BranchService(BranchRepository branches, EmployeeService employees, Clock clock) {
		this.branches = branches;
		this.employees = employees;
		this.clock = clock;
	}

	/**
	 * A page of branches. {@code status} is All, Active, Inactive or "No manager". {@code manager} is any, assigned,
	 * none, or an employee id. Branches are listed oldest first, so a new branch appears at the end.
	 */
	@Transactional(readOnly = true)
	public BranchList list(UUID tenantId, String search, String status, String manager, int page, int pageSize) {
		int size = Math.min(Math.max(pageSize, 1), MAX_PAGE_SIZE);
		int index = Math.max(page, 1) - 1;
		Page<Branch> found = this.branches.findAll(filter(tenantId, search, status, manager),
				PageRequest.of(index, size, Sort.by("createdAt").and(Sort.by("name"))));
		Map<UUID, Integer> staff = this.employees.staffCounts(tenantId);
		Map<UUID, EmployeeView> managers = this.employees.managersOf(tenantId, found.getContent());
		List<BranchRow> rows = new ArrayList<>();
		for (Branch branch : found.getContent()) {
			rows.add(row(branch, staff, managers.get(branch.getId())));
		}
		return new BranchList(rows, found.getTotalElements(), Math.max(1, found.getTotalPages()), counts(tenantId));
	}

	@Transactional(readOnly = true)
	public BranchDetail detail(UUID tenantId, String id) {
		Branch branch = find(tenantId, id);
		EmployeeView manager = this.employees.managersOf(tenantId, List.of(branch)).get(branch.getId());
		return new BranchDetail(view(branch, this.employees.staffCounts(tenantId)), manager,
				new Detail(branch.getCreatedAt(), branch.getManagerSince(), 0, 0, null));
	}

	@Transactional(readOnly = true)
	public BranchView get(UUID tenantId, String id) {
		return view(find(tenantId, id), this.employees.staffCounts(tenantId));
	}

	@Transactional
	public BranchView create(UUID tenantId, BranchRequests.Create request) {
		Map<String, String> errors = new java.util.LinkedHashMap<>(
				BranchRules.check(request.name(), request.address(), request.phone(), request.email(), true));
		BranchStatus status = (request.status() == null) ? BranchStatus.ACTIVE : BranchStatus.fromLabel(request.status());
		if (status == null) {
			errors.put("status", "Choose Active or Inactive");
		}
		if (!errors.isEmpty()) {
			throw ApiException.badRequest("Validation failed", errors);
		}

		String name = BranchRules.squash(request.name());
		if (this.branches.existsByTenantIdAndNameIgnoreCase(tenantId, name)) {
			throw ApiException.conflict(NAME_TAKEN, "name");
		}
		Branch branch = new Branch(UUID.randomUUID(), tenantId, name, BranchRules.squash(request.address()),
				request.phone().trim(), request.email().trim().toLowerCase(Locale.ROOT), status, this.clock.instant());
		return view(save(branch), Map.of());
	}

	@Transactional
	public BranchView update(UUID tenantId, String id, BranchRequests.Update request) {
		Branch branch = find(tenantId, id);
		Map<String, String> errors = new java.util.LinkedHashMap<>(
				BranchRules.check(request.name(), request.address(), request.phone(), request.email(), false));
		BranchStatus status = (request.status() == null) ? null : BranchStatus.fromLabel(request.status());
		if (request.status() != null && status == null) {
			errors.put("status", "Choose Active or Inactive");
		}
		if (!errors.isEmpty()) {
			throw ApiException.badRequest("Validation failed", errors);
		}

		String name = BranchRules.squash(request.name());
		if (name != null && this.branches.existsByTenantIdAndNameIgnoreCaseAndIdNot(tenantId, name, branch.getId())) {
			throw ApiException.conflict(NAME_TAKEN, "name");
		}
		Instant now = this.clock.instant();
		branch.update(name, BranchRules.squash(request.address()),
				(request.phone() == null) ? null : request.phone().trim(),
				(request.email() == null) ? null : request.email().trim().toLowerCase(Locale.ROOT), status, now);
		return view(save(branch), this.employees.staffCounts(tenantId));
	}

	private Branch save(Branch branch) {
		try {
			// Flushed here so that a duplicate name created at the same moment by someone else is caught below.
			return this.branches.saveAndFlush(branch);
		}
		catch (DataIntegrityViolationException ex) {
			throw ApiException.conflict(NAME_TAKEN, "name");
		}
	}

	private Branch find(UUID tenantId, String id) {
		UUID branchId = parse(id);
		if (branchId == null) {
			throw ApiException.notFound(NOT_FOUND);
		}
		// Another tenant's branch gives the same answer as one that does not exist.
		return this.branches.findByIdAndTenantId(branchId, tenantId).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
	}

	private Counts counts(UUID tenantId) {
		return new Counts(this.branches.countByTenantId(tenantId),
				this.branches.countByTenantIdAndStatus(tenantId, BranchStatus.ACTIVE),
				this.branches.countByTenantIdAndStatus(tenantId, BranchStatus.INACTIVE),
				this.branches.countByTenantIdAndManagerEmployeeIdIsNull(tenantId));
	}

	private Specification<Branch> filter(UUID tenantId, String search, String status, String manager) {
		return (root, query, cb) -> {
			List<Predicate> all = new ArrayList<>();
			all.add(cb.equal(root.get("tenantId"), tenantId));

			String text = (search == null) ? "" : search.trim().toLowerCase(Locale.ROOT);
			if (!text.isEmpty()) {
				String pattern = "%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
				all.add(cb.or(cb.like(cb.lower(root.get("name")), pattern, '\\'),
						cb.like(cb.lower(root.get("address")), pattern, '\\'),
						cb.like(cb.lower(root.get("email")), pattern, '\\')));
			}

			if ("No manager".equals(status)) {
				all.add(cb.isNull(root.get("managerEmployeeId")));
			}
			else if (BranchStatus.fromLabel(status) != null) {
				all.add(cb.equal(root.get("status"), BranchStatus.fromLabel(status)));
			}

			if ("none".equals(manager)) {
				all.add(cb.isNull(root.get("managerEmployeeId")));
			}
			else if ("assigned".equals(manager)) {
				all.add(cb.isNotNull(root.get("managerEmployeeId")));
			}
			else if (manager != null && !manager.isBlank() && !"any".equals(manager)) {
				UUID employeeId = parse(manager);
				all.add((employeeId == null) ? cb.disjunction() : cb.equal(root.get("managerEmployeeId"), employeeId));
			}
			return cb.and(all.toArray(new Predicate[0]));
		};
	}

	private static BranchView view(Branch branch, Map<UUID, Integer> staff) {
		return new BranchView(branch.getId().toString(), branch.getName(), branch.getAddress(), branch.getPhone(),
				branch.getEmail(), idOf(branch.getManagerEmployeeId()), staff.getOrDefault(branch.getId(), 0),
				branch.getStatus().label());
	}

	private static BranchRow row(Branch branch, Map<UUID, Integer> staff, EmployeeView manager) {
		return new BranchRow(branch.getId().toString(), branch.getName(), branch.getAddress(), branch.getPhone(),
				branch.getEmail(), idOf(branch.getManagerEmployeeId()), staff.getOrDefault(branch.getId(), 0),
				branch.getStatus().label(), manager);
	}

	private static String idOf(UUID id) {
		return (id == null) ? null : id.toString();
	}

	private static UUID parse(String id) {
		try {
			return UUID.fromString(id);
		}
		catch (IllegalArgumentException | NullPointerException ex) {
			return null;
		}
	}

}
