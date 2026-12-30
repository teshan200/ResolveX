package com.resolvex.ai.triage;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TriageTypesTests {

	private static final RoutingLevel TEAM = new RoutingLevel(1, List.of("Waiter / Waitress"));

	private static final RoutingLevel MANAGER = new RoutingLevel(2, List.of("Branch Manager"));

	@Test
	void acceptsAHierarchy() {
		assertThat(new TriageRequest("Cold soup", List.of(TEAM, MANAGER)).levels()).hasSize(2);
	}

	@Test
	void refusesMissingTextOrHierarchy() {
		assertThatThrownBy(() -> new TriageRequest(" ", List.of(TEAM))).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new TriageRequest("Cold soup", List.of()))
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void neverOffersTheTenantAdmin() {
		RoutingLevel admin = new RoutingLevel(3, List.of("tenant admin"));

		assertThatThrownBy(() -> new TriageRequest("Cold soup", List.of(TEAM, admin)))
			.hasMessageContaining("Tenant Admin");
	}

	@Test
	void refusesRepeatedLevelsAndDesignations() {
		assertThatThrownBy(() -> new TriageRequest("Cold soup", List.of(TEAM, TEAM)))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new TriageRequest("Cold soup",
				List.of(TEAM, new RoutingLevel(2, List.of("waiter / waitress")))))
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void aComplaintNeedsADesignationAndAPriority() {
		assertThatThrownBy(() -> new Assessment(Sentiment.COMPLAINT, null, null, false, Priority.HIGH, 0.9))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> Assessment.praise(1.5)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void theFakeEngineRecordsAndCanFail() {
		FakeTriageEngine engine = new FakeTriageEngine();
		TriageRequest request = new TriageRequest("Lovely food", List.of(TEAM));

		assertThat(engine.assess(request).sentiment()).isEqualTo(Sentiment.PRAISE);
		assertThat(engine.requests()).containsExactly(request);

		engine.willFail();
		assertThatThrownBy(() -> engine.assess(request)).isInstanceOf(TriageUnavailableException.class);
	}

}
