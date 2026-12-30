package com.resolvex.ai.jev;

import java.util.List;

import com.resolvex.ai.triage.Assessment;
import com.resolvex.ai.triage.RoutingLevel;
import com.resolvex.ai.triage.Sentiment;
import com.resolvex.ai.triage.TriageEngine;
import com.resolvex.ai.triage.TriageRequest;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Sends made-up samples to the real Jev service with the key from .env. Skipped unless asked for:
 * RUN_JEV_SAMPLES=true ./mvnw test -Dtest=JevSamplesLiveTests
 */
@SpringBootTest
@TestPropertySource(properties = "spring.ai.systemone.api-key=${TYPESAFE_API_KEY}")
@EnabledIfEnvironmentVariable(named = "RUN_JEV_SAMPLES", matches = "true")
class JevSamplesLiveTests {

	private record Sample(String text, Sentiment expected) {
	}

	private static final List<Sample> SAMPLES = List.of(
			new Sample("The food was lovely and our waiter was very kind.", Sentiment.PRAISE),
			new Sample("The soup was cold and nobody came back to our table.", Sentiment.COMPLAINT),
			new Sample("Great food, but the washroom was dirty.", Sentiment.COMPLAINT),
			new Sample("කෑම හරිම රසයි, බොහොම ස්තූතියි.", Sentiment.PRAISE),
			new Sample("අපි පැයක් බලාගෙන හිටියා, තාම කෑම ආවේ නෑ.", Sentiment.COMPLAINT),
			new Sample("kema godak rasai, service ekath niyamai", Sentiment.PRAISE),
			new Sample("waiter godak rude, apita saddeta katha kala", Sentiment.COMPLAINT),
			new Sample("maru thena, staff ekath hari friendly", Sentiment.PRAISE),
			new Sample("kema hondai eth godak parakku una", Sentiment.COMPLAINT),
			new Sample("toilet eka apirisidui", Sentiment.COMPLAINT),
			new Sample("ada kewata passe godak sathutui, thank you", Sentiment.PRAISE));

	private static final List<RoutingLevel> HIERARCHY = List.of(
			new RoutingLevel(1, List.of("Waiter / Waitress", "Busser / Table Cleaner", "Cashier / POS Operator",
					"Cleaner / Housekeeper", "Delivery Rider / Driver", "General Chef / Line Cook")),
			new RoutingLevel(2, List.of("Head Waiter", "Head Chef / Kitchen Manager", "Cleaning Supervisor",
					"Delivery Supervisor")),
			new RoutingLevel(3, List.of("Floor Supervisor")),
			new RoutingLevel(4, List.of("Branch Manager")));

	private static final List<String> ROUTING = List.of("The waiter was rude to us.",
			"There was a piece of glass in my rice.", "My bill was wrong, I was charged twice.",
			"The branch manager shouted at me in front of everyone.", "The washroom floor was wet and dirty.",
			"waiter godak rude, apita saddeta katha kala");

	@Autowired
	private JevTriageEngine engine;

	@Test
	void readsEnglishSinhalaAndSinglish() {
		int right = 0;
		for (int i = 0; i < SAMPLES.size(); i++) {
			Sample sample = SAMPLES.get(i);
			Assessment assessment = this.engine.assess(new TriageRequest(sample.text(), HIERARCHY));
			System.out.printf("SAMPLE %d expected=%s got=%s confidence=%.2f%n", i + 1, sample.expected(),
					assessment.sentiment(), assessment.confidence());
			if (assessment.sentiment() == sample.expected()) {
				right++;
			}
		}
		assertThat(right).isEqualTo(SAMPLES.size());
	}

	/** Printed for a person to judge: who should get a complaint is not one fixed answer. */
	@Test
	void showsWhereComplaintsGo() {
		for (String text : ROUTING) {
			Assessment a = this.engine.assess(new TriageRequest(text, HIERARCHY));
			System.out.printf("ROUTE \"%s\" -> owner=%s | accused=%s | manager=%s | %s | %.2f%n", text,
					a.ownerDesignation(), a.accusedDesignation(), a.againstBranchManager(), a.priority(),
					a.confidence());
			assertThat(a.sentiment()).isEqualTo(Sentiment.COMPLAINT);
		}
	}

	/** Printed for a person to judge. */
	@Test
	void showsWhoSupervisesWhom() {
		List<String> levelTwo = HIERARCHY.get(1).designations();
		for (String accused : List.of("Waiter / Waitress", "General Chef / Line Cook", "Cleaner / Housekeeper",
				"Delivery Rider / Driver", "Cashier / POS Operator")) {
			TriageEngine.Choice choice = this.engine
				.chooseSupervisor("This person was very rude to me.", accused, levelTwo);
			System.out.printf("SUPERVISOR %s -> %s | %.2f%n", accused, choice.designation(), choice.confidence());
			assertThat(levelTwo).contains(choice.designation());
		}
	}

	/** A branch with no waiters: a complaint about one must not be put on whoever is listed. */
	@Test
	void doesNotBlameAListedRoleForSomeoneElse() {
		List<RoutingLevel> managersOnly = List.of(new RoutingLevel(2, List.of("Assistant Branch Manager")),
				new RoutingLevel(3, List.of("Branch Manager")));

		for (String text : List.of("The waiter was very rude to us.", "waiter godak rude, apita saddeta katha kala",
				"The assistant branch manager was very rude to us.", "The branch manager shouted at me.")) {
			Assessment a = this.engine.assess(new TriageRequest(text, managersOnly));
			System.out.printf("ELSE \"%s\" -> owner=%s | accused=%s | manager=%s%n", text, a.ownerDesignation(),
					a.accusedDesignation(), a.againstBranchManager());
			if (text.contains("waiter")) {
				assertThat(a.accusedDesignation()).isNull();
				assertThat(a.againstBranchManager()).isFalse();
			}
		}
	}

}
