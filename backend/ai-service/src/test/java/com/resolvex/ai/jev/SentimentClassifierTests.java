package com.resolvex.ai.jev;

import java.util.Map;

import com.resolvex.ai.triage.Sentiment;
import com.resolvex.ai.triage.TriageUnavailableException;

import org.junit.jupiter.api.Test;

import org.springframework.ai.decision.DecisionModel;
import org.springframework.ai.decision.DecisionResponse;
import org.springframework.ai.decision.answer.ChoiceAnswer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SentimentClassifierTests {

	private static DecisionModel answering(String value) {
		return (prompt) -> DecisionResponse.builder(prompt)
			.answers(Map.of("sentiment", ChoiceAnswer.builder().value(value).confidence(0.9).build()))
			.build();
	}

	@Test
	void readsWhatJevAnswered() {
		SentimentClassifier.Reading reading = new SentimentClassifier(answering("COMPLAINT")).classify("Cold soup");

		assertThat(reading.sentiment()).isEqualTo(Sentiment.COMPLAINT);
		assertThat(reading.confidence()).isEqualTo(0.9);
	}

	@Test
	void refusesAnAnswerThatWasNotOffered() {
		assertThatThrownBy(() -> new SentimentClassifier(answering("MAYBE")).classify("Cold soup"))
			.isInstanceOf(TriageUnavailableException.class);
	}

	@Test
	void aFailedCallMeansUnavailable() {
		DecisionModel broken = (prompt) -> {
			throw new IllegalStateException("no network");
		};

		assertThatThrownBy(() -> new SentimentClassifier(broken).classify("Cold soup"))
			.isInstanceOf(TriageUnavailableException.class)
			.hasMessageNotContaining("Cold soup");
	}

}
