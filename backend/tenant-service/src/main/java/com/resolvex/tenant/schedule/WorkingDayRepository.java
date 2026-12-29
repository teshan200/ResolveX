package com.resolvex.tenant.schedule;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface WorkingDayRepository extends JpaRepository<WorkingDay, WorkingDayId> {

	List<WorkingDay> findByTenantId(UUID tenantId);

}
