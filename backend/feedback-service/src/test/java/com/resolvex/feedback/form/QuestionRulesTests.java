package com.resolvex.feedback.form;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.resolvex.feedback.common.ApiException;

class QuestionRulesTests {

	private static FormQuestion q(String id, String type, String text, String... options) {
		return new FormQuestion(id, type, text, true, List.of(options));
	}

	/** The "Guest feedback · Dine-in" v5 draft from the Figma Form Builder frame (builder.ts). */
	private static final List<FormQuestion> FIGMA_DRAFT = List.of(
			new FormQuestion("q1", "rating", "How was your visit today?", true, List.of()),
			new FormQuestion("q2", "choice", "How did you dine?", true, List.of("Dine in", "Takeaway", "Delivery")),
			new FormQuestion("q3", "tiles", "Which area was the problem?", true,
					List.of("Food", "Service", "Cleanliness", "Waiting time", "Other")),
			new FormQuestion("q4", "text", "Tell us what happened", true, List.of()),
			new FormQuestion("q5", "dropdown", "Which staff member served you?", true, List.of()));

	private static Map<String, String> draftErrors(String name, List<FormQuestion> questions) {
		return assertThrows(ApiException.class, () -> QuestionRules.checkDraft(name, questions)).errors();
	}

	private static Map<String, String> publishErrors(String name, List<FormQuestion> questions) {
		ApiException error = assertThrows(ApiException.class, () -> QuestionRules.checkPublishable(name, questions));
		assertEquals(400, error.status());
		return error.errors();
	}

	// ---- drafts ----

	@Test
	void theFigmaDraftCanBeSavedAsADraft() {
		assertDoesNotThrow(() -> QuestionRules.checkDraft("Guest feedback · Dine-in", FIGMA_DRAFT));
	}

	@Test
	void anEmptyDraftCanBeSaved() {
		assertDoesNotThrow(() -> QuestionRules.checkDraft("Untitled form", List.of()));
	}

	@Test
	void everyOneOfTheTypesIsAccepted() {
		List<FormQuestion> all = List.of(q("a", "rating", "x"), q("b", "text", "x"), q("c", "choice", "x", "1", "2"),
				q("d", "dropdown", "x", "1", "2"), q("e", "tiles", "x", "1", "2"), q("f", "photo", "x"),
				q("g", "contact", "x"), q("i", "feedback", "x"), new FormQuestion("h", "section", "x", false, List.of()));
		assertDoesNotThrow(() -> QuestionRules.checkPublishable("All types", all));
		assertEquals(9, QuestionType.values().length);
	}

	@Test
	void theFeedbackQuestionMustBeThereOnceAndRequired() {
		FormQuestion feedback = q("f", "feedback", "Your feedback");
		assertDoesNotThrow(() -> QuestionRules.checkFeedback(List.of(q("q1", "rating", "x"), feedback)));
		for (List<FormQuestion> wrong : List.of(List.of(q("q1", "rating", "x")),
				List.of(feedback, q("g", "feedback", "Again")),
				List.of(new FormQuestion("f", "feedback", "Your feedback", false, List.of())))) {
			assertThrows(ApiException.class, () -> QuestionRules.checkFeedback(wrong));
		}
	}

	@Test
	void aDraftMayHaveBlankTextAndNoOptionsYet() {
		assertDoesNotThrow(() -> QuestionRules.checkDraft("Form", List.of(q("q1", "choice", ""))));
	}

	@Test
	void theNameIsRequiredAndLimited() {
		assertEquals("Enter a form name", draftErrors("  ", List.of()).get("name"));
		assertTrue(draftErrors("x".repeat(121), List.of()).containsKey("name"));
		assertDoesNotThrow(() -> QuestionRules.checkDraft("x".repeat(120), List.of()));
	}

	@Test
	void anUnknownTypeIsRefused() {
		assertEquals("Unknown question type", draftErrors("Form", List.of(q("q1", "slider", "x"))).get("questions[0].type"));
		assertTrue(draftErrors("Form", List.of(q("q1", null, "x"))).containsKey("questions[0].type"));
	}

	@Test
	void questionIdsMustBePresentAndUnique() {
		assertTrue(draftErrors("Form", List.of(q("", "text", "x"))).containsKey("questions[0].id"));
		assertEquals("Two questions have the same id",
				draftErrors("Form", List.of(q("q1", "text", "a"), q("q1", "text", "b"))).get("questions[1].id"));
	}

	@Test
	void sizesAreLimited() {
		List<FormQuestion> tooMany = new ArrayList<>();
		for (int i = 0; i <= QuestionRules.MAX_QUESTIONS; i++) {
			tooMany.add(q("q" + i, "text", "x"));
		}
		assertTrue(draftErrors("Form", tooMany).containsKey("questions"));
		assertTrue(draftErrors("Form", List.of(q("q1", "text", "x".repeat(301)))).containsKey("questions[0].text"));
		assertTrue(draftErrors("Form", List.of(q("q1", "choice", "x", "o".repeat(101)))).containsKey("questions[0].options"));
		String[] options = Collections.nCopies(21, "o").toArray(String[]::new);
		assertTrue(draftErrors("Form", List.of(q("q1", "choice", "x", options))).containsKey("questions[0].options"));
	}

	@Test
	void onlyChoiceDropdownAndTilesHaveOptions() {
		assertEquals("This question type has no options",
				draftErrors("Form", List.of(q("q1", "rating", "x", "1"))).get("questions[0].options"));
	}

	@Test
	void aSectionBreakCannotBeRequired() {
		FormQuestion section = new FormQuestion("s1", "section", "Part 2", true, List.of());
		assertTrue(draftErrors("Form", List.of(section)).containsKey("questions[0].required"));
	}

	@Test
	void missingQuestionsAreRefused() {
		assertEquals("Questions are required", draftErrors("Form", null).get("questions"));
	}

	// ---- publishing ----

	@Test
	void theFigmaDraftIsNotReadyBecauseTheStaffDropdownHasNoOptions() {
		Map<String, String> errors = publishErrors("Guest feedback · Dine-in", FIGMA_DRAFT);
		assertEquals(Map.of("questions[4].options", "Add at least 2 options"), errors);
	}

	@Test
	void aCompleteFormCanBePublished() {
		List<FormQuestion> ready = new ArrayList<>(FIGMA_DRAFT.subList(0, 4));
		assertDoesNotThrow(() -> QuestionRules.checkPublishable("Guest feedback · Dine-in", ready));
	}

	@Test
	void publishingNeedsAtLeastOneRealQuestion() {
		assertEquals("Add at least one question before publishing", publishErrors("Form", List.of()).get("questions"));
		FormQuestion section = new FormQuestion("s1", "section", "Part 2", false, List.of());
		assertTrue(publishErrors("Form", List.of(section)).containsKey("questions"));
	}

	@Test
	void publishingNeedsQuestionText() {
		assertEquals("Enter the question text", publishErrors("Form", List.of(q("q1", "text", " "))).get("questions[0].text"));
	}

	@Test
	void publishingNeedsFilledInDifferentOptions() {
		assertEquals("Fill in or remove the empty option",
				publishErrors("Form", List.of(q("q1", "choice", "x", "Yes", ""))).get("questions[0].options"));
		assertEquals("Two options have the same text",
				publishErrors("Form", List.of(q("q1", "tiles", "x", "Food", " food "))).get("questions[0].options"));
	}

	@Test
	void draftRulesStillApplyWhenPublishing() {
		assertTrue(publishErrors(" ", List.of(q("q1", "text", "x"))).containsKey("name"));
	}

}
