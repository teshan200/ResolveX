package com.resolvex.org.hierarchy;

import java.time.Clock;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gives a company its starting hierarchy the first time it is needed. It runs in its own transaction, so that two
 * first requests arriving together cannot break each other: the one that loses simply finds it already there.
 */
@Component
class HierarchySeeder {

	private final HierarchyLevelRepository levels;

	private final DesignationRepository designations;

	private final Clock clock;

	HierarchySeeder(HierarchyLevelRepository levels, DesignationRepository designations, Clock clock) {
		this.levels = levels;
		this.designations = designations;
		this.clock = clock;
	}

	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void seed(UUID tenantId) {
		if (this.designations.countByTenantId(tenantId) > 0) {
			return;
		}
		for (HierarchyDefaults.Level level : HierarchyDefaults.LEVELS) {
			this.levels.save(new HierarchyLevel(UUID.randomUUID(), tenantId, level.number(), level.name()));
			int position = 0;
			for (String name : level.designations()) {
				this.designations
					.save(new Designation(UUID.randomUUID(), tenantId, name, level.number(), position++, this.clock.instant()));
			}
		}
		int position = 0;
		for (String name : HierarchyDefaults.UNUSED) {
			this.designations
				.save(new Designation(UUID.randomUUID(), tenantId, name, null, position++, this.clock.instant()));
		}
		this.designations.flush();
	}

}
