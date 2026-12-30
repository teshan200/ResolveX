package com.resolvex.ai.jev;

import java.util.List;

import com.resolvex.ai.triage.Sentiment;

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

	@Autowired
	private SentimentClassifier classifier;

	@Test
	void readsEnglishSinhalaAndSinglish() {
		int right = 0;
		for (int i = 0; i < SAMPLES.size(); i++) {
			Sample sample = SAMPLES.get(i);
			SentimentClassifier.Reading reading = this.classifier.classify(sample.text());
			System.out.printf("SAMPLE %d expected=%s got=%s confidence=%.2f%n", i + 1, sample.expected(),
					reading.sentiment(), reading.confidence());
			if (reading.sentiment() == sample.expected()) {
				right++;
			}
		}
		assertThat(right).isEqualTo(SAMPLES.size());
	}

}
