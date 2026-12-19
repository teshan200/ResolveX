package com.resolvex.org.hierarchy;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import com.resolvex.org.common.ApiException;
import com.resolvex.org.employee.EmployeeRepository;
import com.resolvex.org.hierarchy.HierarchyDto.Eligible;
import com.resolvex.org.hierarchy.HierarchyDto.EligibleGroup;
import com.resolvex.org.hierarchy.HierarchyDto.LevelDto;

/**
 * The hierarchy of one tenant: ordinary levels 1..n with their designations, plus Branch Manager (n+1) and Tenant
 * Admin (n+2) on top. The tenant always comes from the verified caller. The whole hierarchy is saved at once.
 */
@Service
public class HierarchyService {

	private static final String INVALID = "Invalid configurations can’t be saved";

	private final HierarchyLevelRepository levels;

	private final DesignationRepository designations;

	private final HierarchySeeder seeder;

	private final EmployeeRepository employees;

	private final TransactionTemplate transaction;

	private final Clock clock;

	public HierarchyService(HierarchyLevelRepository levels, DesignationRepository designations,
			HierarchySeeder seeder, EmployeeRepository employees, PlatformTransactionManager transactionManager,
			Clock clock) {
		this.levels = levels;
		this.designations = designations;
		this.seeder = seeder;
		this.employees = employees;
		this.transaction = new TransactionTemplate(transactionManager);
		this.clock = clock;
	}

	public HierarchyDto get(UUID tenantId) {
		ensureSeeded(tenantId);
		return this.transaction.execute((status) -> read(tenantId));
	}

	/** Replaces the whole hierarchy. Nothing is changed unless every rule holds. */
	public HierarchyDto save(UUID tenantId, HierarchyDto request) {
		ensureSeeded(tenantId);
		List<LevelDto> ordinary = ordinaryLevels(request);
		try {
			return this.transaction.execute((status) -> {
				List<Designation> all = this.designations.findByTenantId(tenantId);
				Set<String> known = new LinkedHashSet<>();
				all.forEach((designation) -> known.add(designation.getName()));

				Map<String, String> errors = HierarchyRules.check(ordinary, known);
				if (!errors.isEmpty()) {
					throw ApiException.badRequest(INVALID, errors);
				}

				Map<String, Designation> byName = new HashMap<>();
				all.forEach((designation) -> byName.put(designation.getName().toLowerCase(Locale.ROOT), designation));

				this.levels.deleteAllForTenant(tenantId);
				Set<Designation> placed = new LinkedHashSet<>();
				for (LevelDto level : ordinary) {
					this.levels.save(new HierarchyLevel(UUID.randomUUID(), tenantId, level.level(), level.name().trim()));
					int position = 0;
					for (String name : level.designations()) {
						Designation designation = byName.get(name.trim().toLowerCase(Locale.ROOT));
						designation.place(level.level(), position++);
						placed.add(designation);
					}
				}

				// What is left is unused. The order the administrator sent is kept; anything not mentioned follows.
				List<Designation> unused = new ArrayList<>();
				for (String name : (request.unused() == null) ? List.<String>of() : request.unused()) {
					Designation designation = (name == null) ? null : byName.get(name.trim().toLowerCase(Locale.ROOT));
					if (designation != null && !placed.contains(designation) && !unused.contains(designation)) {
						unused.add(designation);
					}
				}
				all.stream()
					.filter((designation) -> !placed.contains(designation) && !unused.contains(designation))
					.sorted(Comparator.comparingInt(Designation::getPosition))
					.forEach(unused::add);
				int position = 0;
				for (Designation designation : unused) {
					designation.place(null, position++);
				}
				this.designations.saveAll(all);
				this.designations.flush();
				return read(tenantId);
			});
		}
		catch (DataIntegrityViolationException ex) {
			// Two administrators saved at the same moment.
			throw ApiException.conflict("The hierarchy was changed by someone else. Reload and try again.", "levels");
		}
	}

	/** What an employee needs to know about the hierarchy: designations by id and name, and the number of levels. */
	public record Directory(Map<UUID, Designation> byId, Map<String, Designation> byLowerName, int ordinaryLevels) {

		/** The level of a designation, or null when it is not placed on any level. */
		public Integer levelOf(UUID designationId) {
			Designation designation = (designationId == null) ? null : this.byId.get(designationId);
			return (designation == null) ? null : designation.getLevelNumber();
		}

		/** Branch Manager sits directly above the ordinary levels. */
		public int managerLevel() {
			return this.ordinaryLevels + 1;
		}

		/** The designation with this name, but only when it is placed on a level (so it can be given to someone). */
		public Designation placed(String name) {
			Designation designation = (name == null) ? null : this.byLowerName.get(name.trim().toLowerCase(Locale.ROOT));
			return (designation == null || designation.getLevelNumber() == null) ? null : designation;
		}

	}

	/** The company's designations and level count. Gives a new company its starting hierarchy first. */
	public Directory directory(UUID tenantId) {
		ensureSeeded(tenantId);
		return this.transaction.execute((status) -> {
			Map<UUID, Designation> byId = new HashMap<>();
			Map<String, Designation> byName = new HashMap<>();
			for (Designation designation : this.designations.findByTenantId(tenantId)) {
				byId.put(designation.getId(), designation);
				byName.put(designation.getName().toLowerCase(Locale.ROOT), designation);
			}
			return new Directory(byId, byName, this.levels.findByTenantIdOrderByNumberAsc(tenantId).size());
		});
	}

	/** Designations placed on levels, grouped by level (highest first). Branch Manager is not among them. */
	public Eligible eligible(UUID tenantId) {
		HierarchyDto hierarchy = get(tenantId);
		List<EligibleGroup> groups = hierarchy.levels().stream()
			.filter((level) -> !level.reserved() && !level.designations().isEmpty())
			.map((level) -> new EligibleGroup(level.level(), level.name(), level.designations()))
			.toList();
		return new Eligible(groups, hierarchy.unused().size());
	}

	private void ensureSeeded(UUID tenantId) {
		try {
			this.seeder.seed(tenantId);
		}
		catch (DataIntegrityViolationException ex) {
			// Another request seeded it at the same moment. It is there now.
		}
	}

	private HierarchyDto read(UUID tenantId) {
		List<HierarchyLevel> stored = this.levels.findByTenantIdOrderByNumberAsc(tenantId);
		List<Designation> all = this.designations.findByTenantId(tenantId);
		all.sort(Comparator.comparingInt(Designation::getPosition));

		List<LevelDto> ordinary = new ArrayList<>();
		for (HierarchyLevel level : stored) {
			List<String> names = all.stream()
				.filter((designation) -> designation.getLevelNumber() != null
						&& designation.getLevelNumber() == level.getNumber())
				.map(Designation::getName)
				.toList();
			ordinary.add(new LevelDto(level.getNumber(), level.getName(), false, names));
		}
		ordinary.sort(Comparator.comparingInt(LevelDto::level).reversed());

		int n = ordinary.size();
		List<LevelDto> result = new ArrayList<>();
		result.add(new LevelDto(n + 2, HierarchyDefaults.TENANT_ADMIN, true, List.of()));
		result.add(new LevelDto(n + 1, HierarchyDefaults.BRANCH_MANAGER, true, List.of(HierarchyDefaults.BRANCH_MANAGER)));
		result.addAll(ordinary);
		List<String> unused = all.stream()
			.filter((designation) -> designation.getLevelNumber() == null)
			.map(Designation::getName)
			.toList();
		Map<UUID, String> nameOf = new HashMap<>();
		all.forEach((designation) -> nameOf.put(designation.getId(), designation.getName()));
		Map<String, Integer> counts = new java.util.LinkedHashMap<>();
		for (Object[] row : this.employees.countByDesignation(tenantId)) {
			String name = nameOf.get((UUID) row[0]);
			if (name != null) {
				counts.put(name, ((Number) row[1]).intValue());
			}
		}
		return new HierarchyDto(result, unused, counts);
	}

	private static List<LevelDto> ordinaryLevels(HierarchyDto request) {
		if (request == null || request.levels() == null) {
			throw ApiException.badRequest(INVALID, Map.of("levels", "Level 1 must exist and be the lowest level"));
		}
		return request.levels().stream().filter((level) -> !level.reserved()).toList();
	}

}
