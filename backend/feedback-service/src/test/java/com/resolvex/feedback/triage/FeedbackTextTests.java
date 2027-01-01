package com.resolvex.feedback.triage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.resolvex.feedback.form.FormQuestion;
import com.resolvex.feedback.submission.SubmissionAnswer;

import tools.jackson.databind.json.JsonMapper;

class FeedbackTextTests {

	private static final List<FormQuestion> QUESTIONS = List.of(
			new FormQuestion("q1", "rating", "Food", false, List.of()),
			new FormQuestion("q2", "tiles", "Problem area", false, List.of("Cleanliness")),
			new FormQuestion("q3", "rating", "Service", false, List.of()));

	private static SubmissionAnswer answer(String question, String type, String json) {
		return new SubmissionAnswer(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), question, type, json);
	}

	@Test
	void oneLowRatingAmongHighOnesCounts() {
		FeedbackText.Read read = FeedbackText.of(QUESTIONS,
				List.of(answer("q1", "rating", "5"), answer("q3", "rating", "2")), new JsonMapper());

		assertTrue(read.lowRating());
		assertTrue(read.onlyStars());
	}

	@Test
	void aPickedOptionGivesTheModelSomethingToRead() {
		FeedbackText.Read read = FeedbackText.of(QUESTIONS,
				List.of(answer("q1", "rating", "2"), answer("q2", "tiles", "[\"Cleanliness\"]")), new JsonMapper());

		assertFalse(read.onlyStars());
		assertFalse(read.comment());
	}

	@Test
	void staffSeeTheCustomersOwnWordsFirst() {
		List<FormQuestion> questions = List.of(new FormQuestion("q1", "rating", "Food", false, List.of()),
				new FormQuestion("q2", "feedback", "Your feedback", true, List.of()));

		FeedbackText.Read read = FeedbackText.of(questions,
				List.of(answer("q1", "rating", "2"), answer("q2", "feedback", "\"The soup was cold.\"")),
				new JsonMapper());

		assertEquals("The soup was cold.\nFood: 2 out of 5 stars", read.forStaff());
		// The model still reads every question with its answer.
		assertEquals("Food: 2 out of 5 stars\nYour feedback: The soup was cold.", read.text());
	}

	@Test
	void withoutWrittenFeedbackStaffSeeEveryQuestion() {
		FeedbackText.Read read = FeedbackText.of(QUESTIONS, List.of(answer("q1", "rating", "2")), new JsonMapper());

		assertEquals("Food: 2 out of 5 stars", read.forStaff());
	}

}
