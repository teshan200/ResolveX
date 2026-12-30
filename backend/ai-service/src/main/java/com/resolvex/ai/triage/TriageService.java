package com.resolvex.ai.triage;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

/**
 * Decides who gets a complaint. The engine only suggests; these rules decide:
 * <ol>
 * <li>Praise the engine is not sure about is treated as a complaint, so no complaint is hidden.</li>
 * <li>A complaint about the Branch Manager goes to the Tenant Admin, and nothing else does.</li>
 * <li>When the engine is not sure, the Branch Manager gets it, to be reviewed.</li>
 * <li>A complaint about a member of staff goes to the level above them, never to them.</li>
 * <li>Otherwise it goes to the designation that can deal with it.</li>
 * </ol>
 */
@Service
public class TriageService {

	/** Below this the engine's answer is checked by a person. */
	static final double SURE_ENOUGH = 0.5;

	private final TriageEngine engine;

	public TriageService(TriageEngine engine) {
		this.engine = engine;
	}

	public Triage triage(TriageRequest asked) {
		TriageRequest request = withBranchManager(asked);
		Assessment reading = this.engine.assess(request);
		boolean unsure = reading.confidence() < SURE_ENOUGH;

		if (reading.sentiment() == Sentiment.PRAISE && !unsure) {
			return new Triage(Sentiment.PRAISE, null, null, null, false, null, reading.confidence(), false);
		}

		Priority priority = (reading.priority() != null) ? reading.priority() : Priority.NORMAL;
		String accused = reading.accusedDesignation();
		int managerLevel = levelOf(request, TriageRequest.BRANCH_MANAGER);

		// The yes/no answer counts only when no other person was named.
		boolean aboutManager = TriageRequest.BRANCH_MANAGER.equals(accused)
				|| (accused == null && reading.againstBranchManager());
		if (aboutManager) {
			return complaint(TriageRequest.TENANT_ADMIN, managerLevel + 1, TriageRequest.BRANCH_MANAGER, true,
					priority, reading.confidence(), unsure);
		}

		if (unsure) {
			return complaint(TriageRequest.BRANCH_MANAGER, managerLevel, accused, false, priority,
					reading.confidence(), true);
		}

		if (accused != null) {
			RoutingLevel above = levelAbove(request, levelOf(request, accused));
			String supervisor;
			if (above.designations().contains(reading.ownerDesignation())) {
				supervisor = reading.ownerDesignation();
			}
			else if (above.designations().size() == 1) {
				supervisor = above.designations().get(0);
			}
			else {
				TriageEngine.Choice choice = this.engine.chooseSupervisor(request.text(), accused,
						above.designations());
				if (choice.confidence() < SURE_ENOUGH) {
					return complaint(TriageRequest.BRANCH_MANAGER, managerLevel, accused, false, priority,
							choice.confidence(), true);
				}
				supervisor = choice.designation();
			}
			return complaint(supervisor, above.level(), accused, false, priority, reading.confidence(), false);
		}

		String owner = (reading.ownerDesignation() != null) ? reading.ownerDesignation()
				: TriageRequest.BRANCH_MANAGER;
		return complaint(owner, levelOf(request, owner), null, false, priority, reading.confidence(), false);
	}

	private static Triage complaint(String assigned, int level, String accused, boolean aboutManager,
			Priority priority, double confidence, boolean needsReview) {
		return new Triage(Sentiment.COMPLAINT, assigned, level, accused, aboutManager, priority, confidence,
				needsReview);
	}

	/** Every branch has a Branch Manager level, even while nobody holds it. */
	private static TriageRequest withBranchManager(TriageRequest request) {
		boolean present = request.levels()
			.stream()
			.anyMatch((level) -> level.designations().contains(TriageRequest.BRANCH_MANAGER));
		if (present) {
			return request;
		}
		int top = request.levels().stream().mapToInt(RoutingLevel::level).max().orElseThrow();
		List<RoutingLevel> levels = new ArrayList<>(request.levels());
		levels.add(new RoutingLevel(top + 1, List.of(TriageRequest.BRANCH_MANAGER)));
		return new TriageRequest(request.text(), levels);
	}

	private static int levelOf(TriageRequest request, String designation) {
		return request.levels()
			.stream()
			.filter((level) -> level.designations().contains(designation))
			.mapToInt(RoutingLevel::level)
			.findFirst()
			.orElseThrow(() -> new TriageUnavailableException("The engine named an unknown designation"));
	}

	/** The next level up that has anyone on it; levels may have gaps. */
	private static RoutingLevel levelAbove(TriageRequest request, int number) {
		return request.levels()
			.stream()
			.filter((level) -> level.level() > number)
			.min((a, b) -> Integer.compare(a.level(), b.level()))
			.orElseThrow(() -> new TriageUnavailableException("There is no level above"));
	}

}
