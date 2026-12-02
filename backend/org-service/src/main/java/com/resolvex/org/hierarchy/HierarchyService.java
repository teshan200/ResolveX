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

	private final TransactionTemplate transaction;

	private final Clock clock;

	public HierarchyService(HierarchyLevelRepository levels, DesignationRepository designations,
			HierarchySeeder seeder, PlatformTransactionManager transactionManager, Clock clock) {
		this.levels = levels;
		this.designations = designations;
		this.seeder = seeder;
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
		return new HierarchyDto(result, unused);
	}

	private static List<LevelDto> ordinaryLevels(HierarchyDto request) {
		if (request == null || request.levels() == null) {
			throw ApiException.badRequest(INVALID, Map.of("levels", "Level 1 must exist and be the lowest level"));
		}
		return request.levels().stream().filter((level) -> !level.reserved()).toList();
	}

}
