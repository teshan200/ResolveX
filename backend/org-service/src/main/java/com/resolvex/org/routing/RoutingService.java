package com.resolvex.org.routing;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.resolvex.org.branch.BranchRepository;
import com.resolvex.org.common.ApiException;
import com.resolvex.org.hierarchy.HierarchyDto;
import com.resolvex.org.hierarchy.HierarchyDto.LevelDto;
import com.resolvex.org.hierarchy.HierarchyService;

/** Builds the routing hierarchy of one branch from the company's own hierarchy. */
@Service
public class RoutingService {

	private final BranchRepository branches;

	private final HierarchyService hierarchy;

	public RoutingService(BranchRepository branches, HierarchyService hierarchy) {
		this.branches = branches;
		this.hierarchy = hierarchy;
	}

	public RoutingHierarchy forBranch(UUID tenantId, UUID branchId) {
		// Checked first: reading a hierarchy creates the default one, which an unknown company must not get.
		this.branches.findByIdAndTenantId(branchId, tenantId)
			.orElseThrow(() -> ApiException.notFound("Branch not found"));

		HierarchyDto company = this.hierarchy.get(tenantId);
		List<RoutingHierarchy.Level> levels = new ArrayList<>();
		company.levels()
			.stream()
			.filter((level) -> !level.reserved() && !level.designations().isEmpty())
			.sorted(Comparator.comparingInt(LevelDto::level))
			.forEach((level) -> levels.add(new RoutingHierarchy.Level(level.level(), level.designations())));
		// The Branch Manager sits above the ordinary levels. The Tenant Admin is left out on purpose.
		company.levels()
			.stream()
			.filter((level) -> level.reserved() && !level.designations().isEmpty())
			.forEach((level) -> levels.add(new RoutingHierarchy.Level(level.level(), level.designations())));
		return new RoutingHierarchy(levels);
	}

}
