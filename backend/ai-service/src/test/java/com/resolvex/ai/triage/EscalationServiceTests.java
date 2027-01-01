package com.resolvex.ai.triage;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EscalationServiceTests {

	/** Nobody works on level 3 here. */
	private static final TriageRequest REQUEST = new TriageRequest("The table was dirty",
			List.of(new RoutingLevel(5, List.of("Branch Manager")),
					new RoutingLevel(1, List.of("Waiter / Waitress", "Cleaner")),
					new RoutingLevel(2, List.of("Head Waiter", "Cleaning Supervisor")),
					new RoutingLevel(4, List.of("Floor Supervisor"))));

	private final FakeTriageEngine engine = new FakeTriageEngine();

	private final EscalationService service = new EscalationService(this.engine);

	@Test
	void theEngineChoosesBetweenTheRolesOfTheNextLevelOnly() {
		this.engine.willChooseNext("Cleaning Supervisor", 0.8);

		assertThat(this.service.escalate(REQUEST, "Cleaner", 1))
			.isEqualTo(new Escalation("Cleaning Supervisor", 2, 0.8));
		assertThat(this.engine.nextCandidates()).containsExactly(List.of("Head Waiter", "Cleaning Supervisor"));
	}

	@Test
	void anUnsureChoiceStillGoesUpOnlyOneLevel() {
		this.engine.willChooseNext("Head Waiter", 0.1);

		assertThat(this.service.escalate(REQUEST, "Cleaner", 1)).isEqualTo(new Escalation("Head Waiter", 2, 0.1));
	}

	@Test
	void aLevelWithNobodyIsSkippedAndASingleRoleNeedsNoQuestion() {
		assertThat(this.service.escalate(REQUEST, "Head Waiter", 2))
			.isEqualTo(new Escalation("Floor Supervisor", 4, 1));
		assertThat(this.engine.nextCandidates()).isEmpty();
	}

	@Test
	void worksWhenTheCurrentRoleIsNoLongerListed() {
		assertThat(this.service.escalate(REQUEST, "Assistant Manager", 3).designation()).isEqualTo("Floor Supervisor");
	}

	@Test
	void nobodyIsAboveTheBranchManager() {
		Escalation escalation = this.service.escalate(REQUEST, "Branch Manager", 5);

		assertThat(escalation.designation()).isNull();
		assertThat(escalation.level()).isNull();
	}

	@Test
	void aFailingEngineIsReported() {
		this.engine.willFail();

		assertThatThrownBy(() -> this.service.escalate(REQUEST, "Cleaner", 1))
			.isInstanceOf(TriageUnavailableException.class);
	}

}
