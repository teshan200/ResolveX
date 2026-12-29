package com.resolvex.feedback.submission;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.resolvex.feedback.common.ApiException;
import com.resolvex.feedback.form.FormQuestion;
import com.resolvex.feedback.submission.SubmissionRequests.Answer;

class FeedbackAnswerTests {

	private static final List<FormQuestion> FORM = List
		.of(new FormQuestion("feedback", "feedback", "Your feedback", true, List.of()));

	@Test
	void theFeedbackAnswerIsStoredAsText() {
		List<AnswerRules.Checked> checked = AnswerRules.check(FORM,
				List.of(new Answer("feedback", "feedback", "  Great rice  ")), Set.of());

		assertEquals("Great rice", checked.get(0).value());
	}

	@Test
	void itCannotBeLeftOut() {
		assertThrows(ApiException.class, () -> AnswerRules.check(FORM, List.of(), Set.of()));
		assertThrows(ApiException.class,
				() -> AnswerRules.check(FORM, List.of(new Answer("feedback", "feedback", "   ")), Set.of()));
	}

}
