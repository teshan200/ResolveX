package com.resolvex.ai.jev;

import java.util.Map;

import com.resolvex.ai.triage.Sentiment;
import com.resolvex.ai.triage.TriageUnavailableException;

import org.springframework.ai.decision.DecisionModel;
import org.springframework.ai.decision.DecisionResponse;
import org.springframework.ai.decision.answer.ChoiceAnswer;
import org.springframework.ai.decision.question.ChoiceQuestion;
import org.springframework.stereotype.Component;

/** Asks Jev whether a feedback is praise or a complaint. */
@Component
public class SentimentClassifier {

	private static final String QUESTION = "sentiment";

	private static final ChoiceQuestion PRAISE_OR_COMPLAINT = ChoiceQuestion.builder()
		.text("A customer of a restaurant sent this feedback. It may be written in English, Sinhala, Singlish "
				+ "(Sinhala in English letters) or a mix. In Singlish, words such as niyamai, rasai, maru, "
				+ "supiri and hondai are compliments; parakku (late), apirisidu (dirty) and naraka (bad) are "
				+ "problems, and a problem after eth or namuth (but) still makes it a complaint. "
				+ "Is it praise or a complaint?")
		.option(Sentiment.PRAISE.name(), "Only positive or neutral: thanks, compliments, nothing to put right")
		.option(Sentiment.COMPLAINT.name(),
				"Anything that was wrong or should be put right, even if the feedback also praises something")
		.build();

	/** What Jev said, with how sure it is from 0 to 1. */
	public record Reading(Sentiment sentiment, double confidence) {
	}

	private final DecisionModel model;

	public SentimentClassifier(DecisionModel model) {
		this.model = model;
	}

	public Reading classify(String text) {
		DecisionResponse response;
		try {
			response = this.model.call(text, Map.of(QUESTION, PRAISE_OR_COMPLAINT));
		}
		catch (RuntimeException ex) {
			// The cause is kept for the log; the customer's words are never put into the message.
			throw new TriageUnavailableException("Jev could not be asked", ex);
		}
		if (response == null || !response.hasAnswer(QUESTION) || response.isRefused(QUESTION)) {
			throw new TriageUnavailableException("Jev gave no answer");
		}
		ChoiceAnswer answer = response.getChoice(QUESTION);
		Sentiment sentiment = parse(answer.getValue());
		Double confidence = (answer.getConfidence() != null) ? answer.getConfidence() : answer.getProbability();
		return new Reading(sentiment, (confidence != null) ? Math.clamp(confidence, 0.0, 1.0) : 0.0);
	}

	private static Sentiment parse(String value) {
		for (Sentiment sentiment : Sentiment.values()) {
			if (sentiment.name().equals(value)) {
				return sentiment;
			}
		}
		throw new TriageUnavailableException("Jev answered with something that was not offered");
	}

}
