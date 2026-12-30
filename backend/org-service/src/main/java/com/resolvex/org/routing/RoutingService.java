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

/**
 * Builds the routing hierarchy of one branch from the company's own hierarchy. A designation is offered only when an
 * active employee of that branch holds it, so a complaint never lands on a role nobody fills.
 */
@Service
public class RoutingService {

	private final BranchRepository branches;

	private final HierarchyService hierarchy;

	private final EmployeeRepository employees;

	public RoutingService(BranchRepository branches, HierarchyService hierarchy, EmployeeRepository employees) {
		this.employees = employees;
		this.branches = branches;
		this.hierarchy = hierarchy;
	}

	public RoutingHierarchy forBranch(UUID tenantId, UUID branchId) {
		// Checked first: reading a hierarchy creates the default one, which an unknown company must not get.
		this.branches.findByIdAndTenantId(branchId, tenantId)
			.orElseThrow(() -> ApiException.notFound("Branch not found"));

		List<Employee> staff = this.employees.findByTenantIdAndBranchIdAndStatusAndRemovedAtIsNull(tenantId, branchId,
				EmployeeStatus.ACTIVE);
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

}
