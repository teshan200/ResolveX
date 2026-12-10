package com.resolvex.sla.policy;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.resolvex.sla.policy.SlaPolicyRequests.PolicyInput;
import com.resolvex.sla.policy.SlaPolicyResponses.PolicySet;
import com.resolvex.sla.policy.SlaPolicyResponses.PolicyView;

@Service
public class SlaPolicyService {

	private final SlaPolicyRepository repository;

	private final Clock clock;

	SlaPolicyService(SlaPolicyRepository repository, Clock clock) {
		this.repository = repository;
		this.clock = clock;
	}

	/** The company's policies. The first read saves the defaults for any priority it does not have yet. */
	@Transactional
	public PolicySet policies(UUID tenantId) {
		return view(rows(tenantId));
	}

	/** Replaces the targets of all four priorities, or nothing when any of them is not allowed. */
	@Transactional
	public PolicySet save(UUID tenantId, String editor, List<PolicyInput> inputs) {
		Map<Priority, PolicyInput> wanted = SlaPolicyRules.check(inputs);
		List<SlaPolicy> rows = rows(tenantId);
		Instant now = this.clock.instant();
		for (SlaPolicy row : rows) {
			PolicyInput input = wanted.get(row.getPriority());
			row.change(input.acknowledgeMinutes(), input.resolveMinutes(), input.warnAtPercent(), editor, now);
		}
		return view(rows);
	}

	private List<SlaPolicy> rows(UUID tenantId) {
		List<SlaPolicy> saved = this.repository.findByTenantId(tenantId);
		if (saved.size() < Priority.values().length) {
			for (Priority priority : Priority.values()) {
				this.repository.insertIfAbsent(tenantId, priority.name(), priority.defaultAcknowledgeMinutes(),
						priority.defaultResolveMinutes(), priority.defaultWarnAtPercent());
			}
			saved = this.repository.findByTenantId(tenantId);
		}
		return saved;
	}

	private static PolicySet view(List<SlaPolicy> rows) {
		return new PolicySet(rows.stream()
			.sorted(Comparator.comparing(SlaPolicy::getPriority))
			.map(PolicyView::of)
			.toList());
	}

}
