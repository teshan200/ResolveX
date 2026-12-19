package com.resolvex.org.employee;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.resolvex.org.branch.Branch;
import com.resolvex.org.branch.BranchRepository;
import com.resolvex.org.common.ApiException;
import com.resolvex.org.employee.EmployeeResponses.BranchOption;
import com.resolvex.org.employee.EmployeeResponses.Counts;
import com.resolvex.org.employee.EmployeeResponses.EmployeeList;
import com.resolvex.org.employee.EmployeeResponses.EmployeeView;
import com.resolvex.org.employee.EmployeeResponses.Profile;
import com.resolvex.org.hierarchy.Designation;
import com.resolvex.org.hierarchy.HierarchyService;
import com.resolvex.org.hierarchy.HierarchyService.Directory;
import com.resolvex.org.identity.EmployeeAccountClient;

/**
 * The employees of one tenant. The tenant always comes from the verified caller, and every lookup is limited to it.
 * A person's level is never stored: it follows their designation, so it changes when the hierarchy changes.
 */
@Service
public class EmployeeService {

	private static final String BRANCH_MANAGER = "Branch Manager";

	private static final String EMAIL_TAKEN = "An employee with this email already exists.";

	private static final String NOT_FOUND = "Employee not found";

	private static final int MAX_PAGE_SIZE = 100;

	private static final int MAX_FLAGGED = 100;

	private final EmployeeRepository employees;

	private final BranchRepository branches;

	private final HierarchyService hierarchy;

	private final EmployeeAccountClient accounts;

	private final TransactionTemplate transaction;

	private final Clock clock;

	public EmployeeService(EmployeeRepository employees, BranchRepository branches, HierarchyService hierarchy,
			EmployeeAccountClient accounts, PlatformTransactionManager transactionManager, Clock clock) {
		this.employees = employees;
		this.branches = branches;
		this.hierarchy = hierarchy;
		this.accounts = accounts;
		this.transaction = new TransactionTemplate(transactionManager);
		this.clock = clock;
	}

	// ------------------------------------------------------------------------------------------------ reading

	/**
	 * A page of employees. {@code branchId} is a branch id or "All", {@code designation} a name or "All",
	 * {@code level} a number or "All", {@code status} All, Active or Inactive. {@code sort} is name, level or
	 * lastActive. Without a sort, the newest people come first. The counts follow the branch only, as the chips do.
	 */
	public EmployeeList list(UUID tenantId, String search, String branchId, String designation, String level,
			String status, String sort, String direction, int page, int pageSize) {
		return list(tenantId, search, branchId, designation, level, status, sort, direction, page, pageSize, true);
	}

	/** A branch manager's own list: the people in the branch, without the Branch Manager (in the counts too). */
	public EmployeeList listStaff(UUID tenantId, String search, String branchId, String designation, String level,
			String status, String sort, String direction, int page, int pageSize) {
		return list(tenantId, search, branchId, designation, level, status, sort, direction, page, pageSize, false);
	}

	private EmployeeList list(UUID tenantId, String search, String branchId, String designation, String level,
			String status, String sort, String direction, int page, int pageSize, boolean withManagers) {
		Directory directory = this.hierarchy.directory(tenantId);
		return this.transaction.execute((tx) -> {
			Map<UUID, String> branchNames = branchNames(tenantId);
			UUID branchFilter = isAll(branchId) ? null : parse(branchId);
			List<Employee> scoped = new ArrayList<>();
			if (isAll(branchId) || branchFilter != null) {
				for (Employee employee : this.employees.findByTenantIdAndRemovedAtIsNull(tenantId)) {
					if ((withManagers || !employee.isBranchManager())
							&& (branchFilter == null || branchFilter.equals(employee.getBranchId()))) {
						scoped.add(employee);
					}
				}
			}
			List<EmployeeView> views = new ArrayList<>();
			scoped.forEach((employee) -> views.add(view(employee, directory, branchNames)));

			Counts counts = new Counts(views.size(),
					views.stream().filter((v) -> "Active".equals(v.status())).count(),
					views.stream().filter((v) -> "Inactive".equals(v.status())).count());
			List<EmployeeView> flagged = views.stream()
				.filter((v) -> v.level() == null)
				.limit(MAX_FLAGGED)
				.toList();

			String text = (search == null) ? "" : search.trim().toLowerCase(Locale.ROOT);
			Integer levelFilter = isAll(level) ? null : parseInt(level);
			List<EmployeeView> matched = new ArrayList<>(views.stream()
				.filter((v) -> text.isEmpty() || (v.name() + " " + v.email()).toLowerCase(Locale.ROOT).contains(text))
				.filter((v) -> isAll(designation) || v.designation().equalsIgnoreCase(designation.trim()))
				.filter((v) -> isAll(level) || (levelFilter != null && levelFilter.equals(v.level())))
				.filter((v) -> isAll(status) || v.status().equals(status))
				.toList());
			sort(matched, sort, direction);

			int size = Math.min(Math.max(pageSize, 1), MAX_PAGE_SIZE);
			int from = Math.min((Math.max(page, 1) - 1) * size, matched.size());
			int to = Math.min(from + size, matched.size());
			int pageCount = Math.max(1, (int) Math.ceil(matched.size() / (double) size));
			return new EmployeeList(matched.subList(from, to), matched.size(), pageCount, counts, flagged);
		});
	}

	public EmployeeView get(UUID tenantId, String id) {
		Directory directory = this.hierarchy.directory(tenantId);
		return this.transaction.execute((tx) -> view(find(tenantId, id), directory, branchNames(tenantId)));
	}

	/** The profile drawer. Complaints and the SLA figure come from the ticket service, which does not exist yet. */
	public Profile profile(UUID tenantId, String id) {
		return new Profile(get(tenantId, id), "—", List.of());
	}

	/** Branches for the Branch dropdown, oldest first, each with its manager's name. */
	public List<BranchOption> branchOptions(UUID tenantId) {
		return this.transaction.execute((tx) -> {
			List<Branch> all = this.branches.findAll((root, query, cb) -> cb.equal(root.get("tenantId"), tenantId),
					org.springframework.data.domain.Sort.by("createdAt").and(org.springframework.data.domain.Sort.by("name")));
			List<UUID> managerIds = all.stream().map(Branch::getManagerEmployeeId).filter(java.util.Objects::nonNull).toList();
			Map<UUID, String> managerNames = new HashMap<>();
			if (!managerIds.isEmpty()) {
				this.employees.findByTenantIdAndIdInAndRemovedAtIsNull(tenantId, managerIds)
					.forEach((employee) -> managerNames.put(employee.getId(), employee.getFullName()));
			}
			List<BranchOption> options = new ArrayList<>();
			for (Branch branch : all) {
				UUID managerId = branch.getManagerEmployeeId();
				options.add(new BranchOption(branch.getId().toString(), branch.getName(),
						(managerId == null) ? null : managerId.toString(), managerNames.get(managerId)));
			}
			return options;
		});
	}

	/** Number of employees at each branch of the tenant (branch id to count). */
	public Map<UUID, Integer> staffCounts(UUID tenantId) {
		Map<UUID, Integer> counts = new HashMap<>();
		for (Object[] row : this.employees.countByBranch(tenantId)) {
			counts.put((UUID) row[0], ((Number) row[1]).intValue());
		}
		return counts;
	}

	/** The managers of these branches as employee records (branch id to manager). Empty when none has one. */
	public Map<UUID, EmployeeView> managersOf(UUID tenantId, Collection<Branch> branches) {
		List<UUID> managerIds = branches.stream().map(Branch::getManagerEmployeeId).filter(java.util.Objects::nonNull).toList();
		if (managerIds.isEmpty()) {
			return Map.of();
		}
		Directory directory = this.hierarchy.directory(tenantId);
		Map<UUID, String> names = new HashMap<>();
		branches.forEach((branch) -> names.put(branch.getId(), branch.getName()));
		Map<UUID, EmployeeView> byBranch = new HashMap<>();
		for (Employee manager : this.employees.findByTenantIdAndIdInAndRemovedAtIsNull(tenantId, managerIds)) {
			byBranch.put(manager.getBranchId(), view(manager, directory, names));
		}
		return byBranch;
	}

	// ----------------------------------------------------------------------------------------------- changing

	public EmployeeView create(UUID tenantId, EmployeeRequests.Create request) {
		Directory directory = this.hierarchy.directory(tenantId);
		try {
			return this.transaction.execute((tx) -> {
				Map<String, String> errors = new LinkedHashMap<>(EmployeeRules.check(request.name(), request.email(), true));
				EmployeeStatus status = (request.status() == null) ? EmployeeStatus.ACTIVE : EmployeeStatus.fromLabel(request.status());
				if (status == null) {
					errors.put("status", "Choose Active or Inactive");
				}
				Branch branch = branchOf(tenantId, request.branchId());
				if (branch == null) {
					errors.put("branchId", "Choose a branch from your company");
				}
				boolean asManager = Boolean.TRUE.equals(request.branchManager());
				Designation designation = null;
				if (!asManager) {
					designation = directory.placed(request.designation());
					if (designation == null) {
						errors.put("designation", (request.designation() == null || request.designation().isBlank())
								? "Choose a designation from your hierarchy"
								: request.designation() + " is not in your hierarchy");
					}
				}
				if (!errors.isEmpty()) {
					throw ApiException.badRequest("Validation failed", errors);
				}

				String email = request.email().trim().toLowerCase(Locale.ROOT);
				if (this.employees.existsByTenantIdAndEmailIgnoreCaseAndRemovedAtIsNull(tenantId, email)) {
					throw ApiException.conflict(EMAIL_TAKEN, "email");
				}
				if (asManager && branch.getManagerEmployeeId() != null) {
					throw ApiException.conflict(branch.getName() + " already has a Branch Manager", "branchManager");
				}

				Instant now = this.clock.instant();
				Employee employee = new Employee(UUID.randomUUID(), tenantId, branch.getId(),
						EmployeeRules.squash(request.name()), email, asManager ? null : designation.getId(), asManager,
						status, now);
				this.employees.saveAndFlush(employee);
				if (asManager) {
					branch.assignManager(employee.getId(), now);
					this.branches.saveAndFlush(branch);
				}
				// Their sign-in account (and invitation) is made last: if it is refused, nothing above is kept.
				syncAccount(employee);
				return view(employee, directory, branchNames(tenantId));
			});
		}
		catch (DataIntegrityViolationException ex) {
			// Two people added with the same email, or two managers for one branch, at the same moment.
			throw ApiException.conflict(EMAIL_TAKEN, "email");
		}
	}

	/** Adds someone who is not a Branch Manager, for a manager adding to their own branch. */
	public EmployeeView addStaff(UUID tenantId, String branchId, String name, String email, String designation,
			String status) {
		return create(tenantId, new EmployeeRequests.Create(name, email, designation, branchId, status, false));
	}

	public EmployeeView update(UUID tenantId, String id, EmployeeRequests.Update request) {
		Directory directory = this.hierarchy.directory(tenantId);
		try {
			return this.transaction.execute((tx) -> doUpdate(tenantId, id, request, directory));
		}
		catch (DataIntegrityViolationException ex) {
			throw ApiException.conflict("This change clashes with another change. Reload and try again.", "email");
		}
	}

	private EmployeeView doUpdate(UUID tenantId, String id, EmployeeRequests.Update request, Directory directory) {
		Employee employee = find(tenantId, id);
		Map<String, String> errors = new LinkedHashMap<>(EmployeeRules.check(request.name(), request.email(), false));
		EmployeeStatus status = (request.status() == null) ? null : EmployeeStatus.fromLabel(request.status());
		if (request.status() != null && status == null) {
			errors.put("status", "Choose Active or Inactive");
		}
		Branch current = this.branches.findByIdAndTenantId(employee.getBranchId(), tenantId)
			.orElseThrow(() -> ApiException.notFound(NOT_FOUND));
		Branch target = current;
		if (request.branchId() != null) {
			target = branchOf(tenantId, request.branchId());
			if (target == null) {
				errors.put("branchId", "Choose a branch from your company");
			}
		}
		if (!errors.isEmpty()) {
			throw ApiException.badRequest("Validation failed", errors);
		}

		String email = (request.email() == null) ? null : request.email().trim().toLowerCase(Locale.ROOT);
		if (email != null && this.employees.existsByTenantIdAndEmailIgnoreCaseAndRemovedAtIsNullAndIdNot(tenantId, email,
				employee.getId())) {
			throw ApiException.conflict(EMAIL_TAKEN, "email");
		}

		Instant now = this.clock.instant();
		boolean wasManager = employee.isBranchManager();
		String oldEmail = employee.getEmail();
		String oldName = employee.getFullName();
		Employee replaced = null;
		String requested = (request.designation() == null) ? null : request.designation().trim();

		// A Branch Manager who is edited without a new designation stays Branch Manager (of the branch they are in).
		if (BRANCH_MANAGER.equalsIgnoreCase(requested) || (wasManager && requested == null)) {
			UUID currentManager = target.getManagerEmployeeId();
			if (currentManager != null && !currentManager.equals(employee.getId())) {
				// One Branch Manager per branch: the current one has to be replaced on purpose.
				if (!Boolean.TRUE.equals(request.replaceManager())) {
					throw ApiException.conflict(target.getName() + " already has a Branch Manager", "branchManager");
				}
				Designation previousDesignation = directory.placed(request.previousManagerDesignation());
				if (previousDesignation == null) {
					throw ApiException.badRequest("Validation failed",
							Map.of("designation", "Choose a designation for the replaced Branch Manager"));
				}
				Employee previous = this.employees.findByIdAndTenantIdAndRemovedAtIsNull(currentManager, tenantId)
					.orElse(null);
				target.clearManager(now);
				this.branches.saveAndFlush(target);
				if (previous != null) {
					previous.setDesignation(previousDesignation.getId(), now);
					this.employees.saveAndFlush(previous);
					replaced = previous;
				}
			}
			if (wasManager && !current.getId().equals(target.getId())) {
				current.clearManager(now);
				this.branches.saveAndFlush(current);
			}
			employee.moveTo(target.getId(), now);
			employee.makeBranchManager(now);
			this.employees.saveAndFlush(employee);
			if (!employee.getId().equals(target.getManagerEmployeeId())) {
				target.assignManager(employee.getId(), now);
				this.branches.saveAndFlush(target);
			}
		}
		else {
			if (wasManager && requested != null) {
				// Stepping down leaves the branch Unassigned, and needs a designation from the hierarchy.
				// (Leaving the designation out keeps them Branch Manager, for example when only the name changes.)
				if (requested.isBlank()) {
					throw ApiException.badRequest("Validation failed",
							Map.of("designation", "Choose a designation from your hierarchy"));
				}
				Designation designation = directory.placed(requested);
				if (designation == null) {
					throw ApiException.badRequest("Validation failed",
							Map.of("designation", requested + " is not in your hierarchy"));
				}
				current.clearManager(now);
				this.branches.saveAndFlush(current);
				employee.setDesignation(designation.getId(), now);
			}
			else if (!wasManager && requested != null) {
				Designation named = directory.byLowerName().get(requested.toLowerCase(Locale.ROOT));
				boolean unchanged = named != null && named.getId().equals(employee.getDesignationId());
				if (!unchanged) {
					Designation designation = directory.placed(requested);
					if (designation == null) {
						throw ApiException.badRequest("Validation failed",
								Map.of("designation", requested + " is not in your hierarchy"));
					}
					employee.setDesignation(designation.getId(), now);
				}
			}
			if (!employee.getBranchId().equals(target.getId())) {
				employee.moveTo(target.getId(), now);
			}
		}
		employee.update(EmployeeRules.squash(request.name()), email, status, now);
		this.employees.saveAndFlush(employee);
		// Sign-in accounts follow the employee: a new email, a new name, or becoming (or stopping being) a manager.
		if (!employee.getEmail().equals(oldEmail) || !employee.getFullName().equals(oldName)
				|| employee.isBranchManager() != wasManager) {
			syncAccount(employee);
		}
		if (replaced != null) {
			syncAccount(replaced);
		}
		return view(employee, directory, branchNames(tenantId));
	}

	/** Removes an employee. The row is kept (history stays); a removed Branch Manager leaves the branch Unassigned. */
	public void remove(UUID tenantId, String id) {
		this.transaction.executeWithoutResult((tx) -> {
			Employee employee = find(tenantId, id);
			Instant now = this.clock.instant();
			if (employee.isBranchManager()) {
				this.branches.findByIdAndTenantId(employee.getBranchId(), tenantId).ifPresent((branch) -> {
					if (employee.getId().equals(branch.getManagerEmployeeId())) {
						branch.clearManager(now);
						this.branches.saveAndFlush(branch);
					}
				});
			}
			employee.remove(now);
			this.employees.saveAndFlush(employee);
			// If the account cannot be deleted, the employee stays too: otherwise a removed person could still sign in.
			this.accounts.remove(employee.getId());
		});
	}

	/** The sign-in account matches the employee: a Branch Manager signs in as one, everyone else as staff. */
	private void syncAccount(Employee employee) {
		this.accounts.save(employee.getId(), employee.getFullName(), employee.getEmail(),
				employee.isBranchManager() ? "BRANCH_MANAGER" : "STAFF");
	}

	// ----------------------------------------------------------------------------------------------- helpers

	private Employee find(UUID tenantId, String id) {
		UUID employeeId = parse(id);
		if (employeeId == null) {
			throw ApiException.notFound(NOT_FOUND);
		}
		// Another tenant's employee gives the same answer as one that does not exist.
		return this.employees.findByIdAndTenantIdAndRemovedAtIsNull(employeeId, tenantId)
			.orElseThrow(() -> ApiException.notFound(NOT_FOUND));
	}

	private Branch branchOf(UUID tenantId, String branchId) {
		UUID id = parse(branchId);
		return (id == null) ? null : this.branches.findByIdAndTenantId(id, tenantId).orElse(null);
	}

	private Map<UUID, String> branchNames(UUID tenantId) {
		Map<UUID, String> names = new HashMap<>();
		this.branches.findAll((root, query, cb) -> cb.equal(root.get("tenantId"), tenantId))
			.forEach((branch) -> names.put(branch.getId(), branch.getName()));
		return names;
	}

	private EmployeeView view(Employee employee, Directory directory, Map<UUID, String> branchNames) {
		boolean manager = employee.isBranchManager();
		Designation designation = manager ? null : directory.byId().get(employee.getDesignationId());
		Integer level = manager ? Integer.valueOf(directory.managerLevel()) : directory.levelOf(employee.getDesignationId());
		boolean active = employee.getStatus() == EmployeeStatus.ACTIVE;
		return new EmployeeView(employee.getId().toString(), employee.getFullName(),
				EmployeeRules.initials(employee.getFullName()), employee.getEmail(),
				manager ? BRANCH_MANAGER : (designation == null ? "" : designation.getName()),
				employee.getBranchId().toString(), branchNames.getOrDefault(employee.getBranchId(), ""),
				employee.getStatus().label(), level, employee.getLastActiveAt(), employee.getCreatedAt(), 0,
				active ? "In Shift" : null, null);
	}

	private void sort(List<EmployeeView> list, String sort, String direction) {
		Instant now = this.clock.instant();
		Comparator<EmployeeView> byNewest = Comparator.comparing(EmployeeView::createdAt).reversed()
			.thenComparing((v) -> v.name().toLowerCase(Locale.ROOT));
		if (sort == null || sort.isBlank()) {
			list.sort(byNewest);
			return;
		}
		Comparator<EmployeeView> order = switch (sort) {
			case "name" -> Comparator.comparing((EmployeeView v) -> v.name().toLowerCase(Locale.ROOT));
			case "level" -> Comparator.comparingInt((EmployeeView v) -> (v.level() == null) ? 0 : v.level());
			// Fewer minutes since they were last seen comes first when ascending.
			case "lastActive" -> Comparator.comparingLong((EmployeeView v) -> Duration
				.between((v.lastActiveAt() == null) ? v.createdAt() : v.lastActiveAt(), now).toMinutes());
			default -> byNewest;
		};
		list.sort("desc".equalsIgnoreCase(direction) ? order.reversed() : order);
	}

	private static boolean isAll(String value) {
		return value == null || value.isBlank() || "All".equals(value);
	}

	private static UUID parse(String id) {
		try {
			return UUID.fromString(id);
		}
		catch (IllegalArgumentException | NullPointerException ex) {
			return null;
		}
	}

	private static Integer parseInt(String value) {
		try {
			return Integer.valueOf(value.trim());
		}
		catch (NumberFormatException | NullPointerException ex) {
			return null;
		}
	}

}
