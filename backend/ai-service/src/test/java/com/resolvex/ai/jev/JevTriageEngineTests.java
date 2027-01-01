package com.resolvex.ai.jev;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.resolvex.ai.triage.Assessment;
import com.resolvex.ai.triage.Priority;
import com.resolvex.ai.triage.RoutingLevel;
import com.resolvex.ai.triage.Sentiment;
import com.resolvex.ai.triage.TriageRequest;
import com.resolvex.ai.triage.TriageUnavailableException;

import org.junit.jupiter.api.Test;

import org.springframework.ai.decision.DecisionModel;
import org.springframework.ai.decision.DecisionPrompt;
import org.springframework.ai.decision.DecisionResponse;
import org.springframework.ai.decision.answer.ChoiceAnswer;
import org.springframework.ai.decision.answer.DecisionAnswer;
import org.springframework.ai.decision.answer.YesNoAnswer;
import org.springframework.ai.decision.question.ChoiceQuestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JevTriageEngineTests {

	private static final TriageRequest REQUEST = new TriageRequest("The waiter was rude",
			List.of(new RoutingLevel(2, List.of("Branch Manager")),
					new RoutingLevel(1, List.of("Waiter / Waitress"))));

	private DecisionPrompt asked;

	private DecisionModel answering(String sentiment, String owner, String accused) {
		return (prompt) -> {
			this.asked = prompt;
			Map<String, DecisionAnswer> answers = new LinkedHashMap<>();
			answers.put("sentiment", choice(sentiment, 0.7));
			answers.put("priority", choice("HIGH", 0.6));
			answers.put("owner", choice(owner, 0.9));
			answers.put("accused", choice(accused, 0.8));
			answers.put("against_branch_manager", YesNoAnswer.builder().probability(0.1).build());
			return DecisionResponse.builder(prompt).answers(answers).build();
		};
	}

	/** Answers only the question about the role, the one thing asked when a complaint moves up. */
	private DecisionModel choosing(String role) {
		return (prompt) -> {
			this.asked = prompt;
			return DecisionResponse.builder(prompt).answers(Map.of("owner", choice(role, 0.9))).build();
		};
	}

	private static ChoiceAnswer choice(String value, double confidence) {
		return ChoiceAnswer.builder().value(value).confidence(confidence).build();
	}

	private List<String> offered(String question) {
		return ((ChoiceQuestion) this.asked.getQuestions().get(question)).getOptionNames();
	}

	@Test
	void offersOnlyTheCompanysDesignationsLowestLevelFirst() {
		new JevTriageEngine(answering("COMPLAINT", "Branch Manager", "Waiter / Waitress")).assess(REQUEST);

		assertThat(offered("owner")).containsExactly("Waiter / Waitress", "Branch Manager");
		assertThat(offered("accused")).containsExactly("Waiter / Waitress", "Branch Manager", "SOMEONE_ELSE",
				"NOBODY");
	}

	@Test
	void readsAComplaint() {
		Assessment assessment = new JevTriageEngine(answering("COMPLAINT", "Branch Manager", "Waiter / Waitress"))
			.assess(REQUEST);

		assertThat(assessment).isEqualTo(new Assessment(Sentiment.COMPLAINT, "Branch Manager", "Waiter / Waitress",
				false, Priority.HIGH, 0.9));
	}

	@Test
	void praiseCarriesHowSureItIsThatItIsPraise() {
		Assessment assessment = new JevTriageEngine(answering("PRAISE", "Branch Manager", "NOBODY")).assess(REQUEST);

		assertThat(assessment.sentiment()).isEqualTo(Sentiment.PRAISE);
		assertThat(assessment.accusedDesignation()).isNull();
		assertThat(assessment.confidence()).isEqualTo(0.7);
	}

	@Test
	void someoneWhoseRoleIsNotListedBlamesNobodyListed() {
		Assessment assessment = new JevTriageEngine(answering("COMPLAINT", "Branch Manager", "SOMEONE_ELSE"))
			.assess(REQUEST);

		assertThat(assessment.accusedDesignation()).isNull();
		assertThat(assessment.againstBranchManager()).isFalse();
		assertThat(assessment.ownerDesignation()).isEqualTo("Branch Manager");
	}

	@Test
	void refusesADesignationTheCompanyDoesNotHave() {
		JevTriageEngine engine = new JevTriageEngine(answering("COMPLAINT", "Bartender", "NOBODY"));

		assertThatThrownBy(() -> engine.assess(REQUEST)).isInstanceOf(TriageUnavailableException.class);
	}

	@Test
	void choosesTheNextRoleFromTheCandidatesOnly() {
		List<String> candidates = List.of("Head Waiter", "Cleaning Supervisor");

		var choice = new JevTriageEngine(choosing("Cleaning Supervisor")).chooseNext("The table was dirty",
				"Cleaner", candidates);

		assertThat(choice.designation()).isEqualTo("Cleaning Supervisor");
		assertThat(choice.confidence()).isEqualTo(0.9);
		assertThat(offered("owner")).containsExactlyElementsOf(candidates);
		JevTriageEngine wrong = new JevTriageEngine(choosing("Bartender"));
		assertThatThrownBy(() -> wrong.chooseNext("The table was dirty", "Cleaner", candidates))
			.isInstanceOf(TriageUnavailableException.class);
	}

	@Test
	void aFailedCallMeansUnavailable() {
		DecisionModel broken = (prompt) -> {
			throw new IllegalStateException("no network");
		};

		assertThatThrownBy(() -> new JevTriageEngine(broken).assess(REQUEST))
			.isInstanceOf(TriageUnavailableException.class)
			.hasMessageNotContaining("rude");
	}

}
