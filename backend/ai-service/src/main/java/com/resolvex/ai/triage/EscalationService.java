package com.resolvex.ai.triage;

import java.util.Comparator;
import java.util.Optional;

import org.springframework.stereotype.Service;

/**
 * Picks the role a complaint moves up to. It always goes to the next level that has anyone on it, one level at a
 * time. The engine only chooses between the roles of that level, so an unsure answer never skips a level.
 */
@Service
public class EscalationService {

	private final TriageEngine engine;

	public EscalationService(TriageEngine engine) {
		this.engine = engine;
	}

	/**
	 * @param fromLevel the level that has the complaint now. Given by the caller, as its role may no longer be listed
	 */
	public Escalation escalate(TriageRequest request, String fromDesignation, int fromLevel) {
		Optional<RoutingLevel> above = request.levels()
			.stream()
			.filter((level) -> level.level() > fromLevel)
			.min(Comparator.comparingInt(RoutingLevel::level));
		if (above.isEmpty()) {
			return Escalation.AT_THE_TOP;
		}
		RoutingLevel next = above.get();
		if (next.designations().size() == 1) {
			return new Escalation(next.designations().get(0), next.level(), 1);
		}
		TriageEngine.Choice choice = this.engine.chooseNext(request.text(), fromDesignation, next.designations());
		return new Escalation(choice.designation(), next.level(), choice.confidence());
	}

}
