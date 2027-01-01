package com.resolvex.org.routing;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.resolvex.org.branch.BranchRepository;
import com.resolvex.org.common.ApiException;
import com.resolvex.org.employee.Employee;
import com.resolvex.org.employee.EmployeeRepository;
import com.resolvex.org.employee.EmployeeStatus;
import com.resolvex.org.hierarchy.Designation;
import com.resolvex.org.hierarchy.HierarchyDto;
import com.resolvex.org.hierarchy.HierarchyDto.LevelDto;
import com.resolvex.org.hierarchy.HierarchyService;
import com.resolvex.org.mybreak.BreakRequestRepository;

/**
 * Builds the routing hierarchy of one branch from the company's own hierarchy. A designation is offered only when an
 * active employee of that branch holds it, so a complaint never lands on a role nobody fills.
 */
@Service
public class RoutingService {

	private static final String BRANCH_MANAGER = "Branch Manager";

	private final BranchRepository branches;

	private final HierarchyService hierarchy;

	private final EmployeeRepository employees;

	private final BreakRequestRepository breaks;

	public RoutingService(BranchRepository branches, HierarchyService hierarchy, EmployeeRepository employees,
			BreakRequestRepository breaks) {
		this.employees = employees;
		this.branches = branches;
		this.hierarchy = hierarchy;
		this.breaks = breaks;
	}

	public RoutingHierarchy forBranch(UUID tenantId, UUID branchId) {
		List<Employee> staff = activeStaff(tenantId, branchId);
		HierarchyDto company = this.hierarchy.get(tenantId);
		Map<UUID, Designation> designations = this.hierarchy.directory(tenantId).byId();
		Set<String> held = staff.stream()
			.map(Employee::getDesignationId)
			.filter(Objects::nonNull)
			.map(designations::get)
			.filter(Objects::nonNull)
			.map(Designation::getName)
			.collect(Collectors.toSet());

		List<RoutingHierarchy.Level> levels = new ArrayList<>();
		company.levels()
			.stream()
			.filter((level) -> !level.reserved())
			.sorted(Comparator.comparingInt(LevelDto::level))
			.forEach((level) -> {
				List<String> names = level.designations().stream().filter(held::contains).toList();
				if (!names.isEmpty()) {
					levels.add(new RoutingHierarchy.Level(level.level(), names));
				}
			});
		// The Branch Manager sits above the ordinary levels and is always listed. The Tenant Admin is left out on purpose.
		company.levels()
			.stream()
			.filter((level) -> level.reserved() && !level.designations().isEmpty())
			.forEach((level) -> levels.add(new RoutingHierarchy.Level(level.level(), level.designations())));
		return new RoutingHierarchy(levels, staff.stream().anyMatch(Employee::isBranchManager));
	}

	/**
	 * The active people of a branch who hold a designation (or are its Branch Manager) and are not on a break. Empty
	 * when there is nobody, or when the company no longer has that designation.
	 */
	public AvailableEmployees available(UUID tenantId, UUID branchId, String designation) {
		List<Employee> staff = activeStaff(tenantId, branchId);
		Map<UUID, Designation> designations = this.hierarchy.directory(tenantId).byId();
		List<Employee> holders = staff.stream()
			.filter((person) -> designation.equalsIgnoreCase(roleOf(person, designations)))
			.toList();
		if (holders.isEmpty()) {
			return new AvailableEmployees(List.of());
		}
		Set<UUID> onBreak = this.breaks.findOnBreak(tenantId, holders.stream().map(Employee::getId).toList());
		return new AvailableEmployees(holders.stream()
			.filter((person) -> !onBreak.contains(person.getId()))
			.sorted(Comparator.comparing(Employee::getFullName).thenComparing(Employee::getId))
			.map((person) -> new AvailableEmployees.Person(person.getId(), person.getFullName()))
			.toList());
	}

	/** Null when the person's designation is not known. */
	private static String roleOf(Employee person, Map<UUID, Designation> designations) {
		if (person.isBranchManager()) {
			return BRANCH_MANAGER;
		}
		Designation held = (person.getDesignationId() != null) ? designations.get(person.getDesignationId()) : null;
		return (held != null) ? held.getName() : null;
	}

	private List<Employee> activeStaff(UUID tenantId, UUID branchId) {
		// Checked first: reading a hierarchy creates the default one, which an unknown company must not get.
		this.branches.findByIdAndTenantId(branchId, tenantId)
			.orElseThrow(() -> ApiException.notFound("Branch not found"));
		return this.employees.findByTenantIdAndBranchIdAndStatusAndRemovedAtIsNull(tenantId, branchId,
				EmployeeStatus.ACTIVE);
	}

}
