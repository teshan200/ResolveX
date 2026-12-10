package com.resolvex.sla.policy;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.resolvex.sla.policy.SlaPolicyResponses.PolicySet;
import com.resolvex.sla.policy.SlaPolicyResponses.PolicyView;

@Service
public class SlaPolicyService {

	private final SlaPolicyRepository repository;

	SlaPolicyService(SlaPolicyRepository repository) {
		this.repository = repository;
	}

	/** The company's policies. The first read saves the defaults for any priority it does not have yet. */
	@Transactional
	public PolicySet policies(UUID tenantId) {
		List<SlaPolicy> saved = this.repository.findByTenantId(tenantId);
		if (saved.size() < Priority.values().length) {
			for (Priority priority : Priority.values()) {
				this.repository.insertIfAbsent(tenantId, priority.name(), priority.defaultAcknowledgeMinutes(),
						priority.defaultResolveMinutes(), priority.defaultWarnAtPercent());
			}
			saved = this.repository.findByTenantId(tenantId);
		}
		return new PolicySet(saved.stream()
			.sorted(Comparator.comparing(SlaPolicy::getPriority))
			.map(PolicyView::of)
			.toList());
	}

}
