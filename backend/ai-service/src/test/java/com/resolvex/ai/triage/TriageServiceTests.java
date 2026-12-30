package com.resolvex.ai.triage;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TriageServiceTests {

	private static final TriageRequest REQUEST = new TriageRequest("Something happened",
			List.of(new RoutingLevel(1, List.of("Waiter / Waitress", "Cashier")),
					new RoutingLevel(2, List.of("Head Waiter", "Head Chef")),
					new RoutingLevel(3, List.of("Floor Supervisor")),
					new RoutingLevel(4, List.of("Branch Manager"))));

	private final FakeTriageEngine engine = new FakeTriageEngine();

	private final TriageService service = new TriageService(this.engine);

	private Triage complaint(String owner, String accused, boolean againstManager, double confidence) {
		this.engine.willAnswer(new Assessment(Sentiment.COMPLAINT, owner, accused, againstManager, Priority.HIGH,
				confidence));
		return this.service.triage(REQUEST);
	}

	@Test
	void surePraiseAssignsNobody() {
		this.engine.willAnswer(Assessment.praise(0.9));

		Triage triage = this.service.triage(REQUEST);

		assertThat(triage.sentiment()).isEqualTo(Sentiment.PRAISE);
		assertThat(triage.assignedDesignation()).isNull();
		assertThat(triage.priority()).isNull();
	}

	@Test
	void unsurePraiseIsAComplaintForTheManagerToReview() {
		this.engine.willAnswer(new Assessment(Sentiment.PRAISE, "Cashier", null, false, Priority.NORMAL, 0.46));

		Triage triage = this.service.triage(REQUEST);

		assertThat(triage.sentiment()).isEqualTo(Sentiment.COMPLAINT);
		assertThat(triage.assignedDesignation()).isEqualTo("Branch Manager");
		assertThat(triage.needsReview()).isTrue();
	}

	@Test
	void anOrdinaryComplaintGoesToWhoCanDealWithIt() {
		Triage triage = complaint("Cashier", null, false, 0.9);

		assertThat(triage.assignedDesignation()).isEqualTo("Cashier");
		assertThat(triage.assignedLevel()).isEqualTo(1);
		assertThat(triage.needsReview()).isFalse();
	}

	@Test
	void staffNeverGetAComplaintAboutThemselves() {
		this.engine.willChooseSupervisor("Head Waiter", 0.8);

		Triage triage = complaint("Waiter / Waitress", "Waiter / Waitress", false, 0.9);

		assertThat(triage.assignedDesignation()).isEqualTo("Head Waiter");
		assertThat(triage.assignedLevel()).isEqualTo(2);
		assertThat(this.engine.supervisorCandidates()).containsExactly(List.of("Head Waiter", "Head Chef"));
	}

	@Test
	void theOnlyRoleOfTheLevelAboveNeedsNoSecondQuestion() {
		Triage triage = complaint("Head Waiter", "Head Waiter", false, 0.9);

		assertThat(triage.assignedDesignation()).isEqualTo("Floor Supervisor");
		assertThat(this.engine.supervisorCandidates()).isEmpty();
	}

	@Test
	void onlyAComplaintAboutTheBranchManagerReachesTheTenantAdmin() {
		Triage triage = complaint("Branch Manager", "Branch Manager", true, 0.9);

		assertThat(triage.assignedDesignation()).isEqualTo("Tenant Admin");
		assertThat(triage.assignedLevel()).isEqualTo(5);
		assertThat(triage.againstBranchManager()).isTrue();

		assertThat(complaint("Branch Manager", null, false, 0.9).assignedDesignation()).isEqualTo("Branch Manager");
		assertThat(complaint("Floor Supervisor", "Floor Supervisor", true, 0.9).assignedDesignation())
			.isEqualTo("Branch Manager");
	}

	@Test
	void anUnsureComplaintAboutNobodyGoesToTheBranchManager() {
		Triage triage = complaint("Cashier", null, false, 0.3);

		assertThat(triage.assignedDesignation()).isEqualTo("Branch Manager");
		assertThat(triage.needsReview()).isTrue();
	}

	@Test
	void anUnsureComplaintAboutStaffGoesToTheBranchManager() {
		Triage unsureReading = complaint("Cashier", "Cashier", false, 0.3);

		assertThat(unsureReading.assignedDesignation()).isEqualTo("Branch Manager");
		assertThat(unsureReading.accusedDesignation()).isEqualTo("Cashier");
		assertThat(unsureReading.needsReview()).isTrue();

		this.engine.willChooseSupervisor("Head Waiter", 0.2);
		Triage unsureChoice = complaint("Cashier", "Cashier", false, 0.9);

		assertThat(unsureChoice.assignedDesignation()).isEqualTo("Branch Manager");
		assertThat(unsureChoice.needsReview()).isTrue();
	}

	@Test
	void theBranchManagerLevelIsAddedWhenNobodyHoldsIt() {
		this.engine.willAnswer(
				new Assessment(Sentiment.COMPLAINT, "Cashier", null, false, Priority.HIGH, 0.2));

		Triage triage = this.service
			.triage(new TriageRequest("Wrong bill", List.of(new RoutingLevel(1, List.of("Cashier")))));

		assertThat(triage.assignedDesignation()).isEqualTo("Branch Manager");
		assertThat(triage.assignedLevel()).isEqualTo(2);
	}

}
