package com.resolvex.ai.jev;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.resolvex.ai.triage.Assessment;
import com.resolvex.ai.triage.Priority;
import com.resolvex.ai.triage.RoutingLevel;
import com.resolvex.ai.triage.Sentiment;
import com.resolvex.ai.triage.TriageEngine;
import com.resolvex.ai.triage.TriageRequest;
import com.resolvex.ai.triage.TriageUnavailableException;

import org.springframework.ai.decision.DecisionModel;
import org.springframework.ai.decision.DecisionResponse;
import org.springframework.ai.decision.answer.ChoiceAnswer;
import org.springframework.ai.decision.question.ChoiceQuestion;
import org.springframework.ai.decision.question.DecisionQuestion;
import org.springframework.ai.decision.question.YesNoQuestion;
import org.springframework.stereotype.Component;

/**
 * Reads a feedback with Jev, in one call. Jev can only pick from the designations it is offered, which are the ones
 * in the request: the company's own hierarchy.
 */
@Component
public class JevTriageEngine implements TriageEngine {

	static final String SENTIMENT = "sentiment";

	static final String OWNER = "owner";

	static final String ACCUSED = "accused";

	static final String AGAINST_MANAGER = "against_branch_manager";

	static final String PRIORITY = "priority";

	static final String NOBODY = "NOBODY";

	/** A person is complained about, but their role is not one the branch has. */
	static final String SOMEONE_ELSE = "SOMEONE_ELSE";

	private static final String CONTEXT = "A customer of a restaurant sent this feedback. It may be written in "
			+ "English, Sinhala, Singlish (Sinhala in English letters) or a mix. ";

	private static final ChoiceQuestion PRAISE_OR_COMPLAINT = ChoiceQuestion.builder()
		.text(CONTEXT + "In Singlish, words such as niyamai, rasai, maru, supiri and hondai are compliments; parakku "
				+ "(late), apirisidu (dirty) and naraka (bad) are problems, and a problem after eth or namuth (but) "
				+ "still makes it a complaint. Is it praise or a complaint?")
		.option(Sentiment.PRAISE.name(), "Only positive or neutral: thanks, compliments, nothing to put right")
		.option(Sentiment.COMPLAINT.name(),
				"Anything that was wrong or should be put right, even if the feedback also praises something")
		.build();

	private static final ChoiceQuestion HOW_URGENT = ChoiceQuestion.builder()
		.text(CONTEXT + "How urgent is the problem in it?")
		.option(Priority.CRITICAL.name(),
				"Danger to health or safety: spoiled or unsafe food, something foreign in food, injury, violence, "
						+ "harassment")
		.option(Priority.HIGH.name(), "Spoils the visit and needs action now: rude staff, very long wait, wrong bill")
		.option(Priority.MEDIUM.name(), "A clear fault that can be put right: cold dish, wrong order, dirty table")
		.option(Priority.NORMAL.name(), "A small matter or a suggestion: music, decoration, menu ideas")
		.build();

	private static final YesNoQuestion ABOUT_THE_MANAGER = YesNoQuestion
		.of(CONTEXT + "Is it a complaint about the personal conduct of the Branch Manager (the manager of the whole "
				+ "branch, not an assistant manager, supervisor or other staff)?");

	private final DecisionModel model;

	public JevTriageEngine(DecisionModel model) {
		this.model = model;
	}

	@Override
	public Assessment assess(TriageRequest request) {
		Map<String, String> designations = describe(request.levels());

		Map<String, DecisionQuestion> questions = new LinkedHashMap<>();
		questions.put(SENTIMENT, PRAISE_OR_COMPLAINT);
		questions.put(PRIORITY, HOW_URGENT);
		questions.put(AGAINST_MANAGER, ABOUT_THE_MANAGER);
		// With a single designation there is nothing to choose.
		if (designations.size() > 1) {
			questions.put(OWNER, ChoiceQuestion.builder()
				.text(CONTEXT + "If something is wrong, which one role should deal with it first? Choose the lowest "
						+ "level that can put it right: a single mistake stays with the staff doing that work, a "
						+ "repeated or area-wide problem goes to the lead of that area, a matter for the whole "
						+ "branch goes higher.")
				.options(designations)
				.build());
		}
		Map<String, String> people = new LinkedHashMap<>(designations);
		// Without this the model has to pick the nearest listed role, and blames someone who did nothing.
		people.put(SOMEONE_ELSE,
				"It is about a particular person, but their role is not among the others listed here. Choose this "
						+ "rather than a similar or more senior role");
		people.put(NOBODY, "The complaint is not about how a particular person behaved or did their work");
		questions.put(ACCUSED,
				ChoiceQuestion.builder()
					.text(CONTEXT + "Is it about the behaviour or work of a particular staff member? If so, what is "
							+ "that person's role?")
					.options(people)
					.build());

		DecisionResponse response;
		try {
			response = this.model.call(request.text(), questions);
		}
		catch (RuntimeException ex) {
			// The cause is kept for the log; the customer's words are never put into the message.
			throw new TriageUnavailableException("Jev could not be asked", ex);
		}

		ChoiceAnswer sentimentAnswer = answer(response, SENTIMENT);
		Sentiment sentiment = parse(Sentiment.class, sentimentAnswer.getValue());
		Priority priority = parse(Priority.class, answer(response, PRIORITY).getValue());

		ChoiceAnswer ownerAnswer = (designations.size() > 1) ? answer(response, OWNER) : null;
		String owner = (ownerAnswer != null) ? offered(ownerAnswer.getValue(), designations)
				: designations.keySet().iterator().next();

		String about = answer(response, ACCUSED).getValue();
		boolean someoneElse = SOMEONE_ELSE.equals(about);
		String accused = (someoneElse || NOBODY.equals(about)) ? null : offered(about, designations);

		if (!response.hasAnswer(AGAINST_MANAGER) || response.isRefused(AGAINST_MANAGER)) {
			throw new TriageUnavailableException("Jev gave no answer");
		}
		// A person outside the list is not the Branch Manager, who is always on it.
		boolean againstManager = sentiment == Sentiment.COMPLAINT && !someoneElse
				&& response.getYesNo(AGAINST_MANAGER).isYes();

		// How sure we are of what matters: of the assignment for a complaint, of it being praise otherwise.
		double confidence = (sentiment == Sentiment.PRAISE || ownerAnswer == null) ? confidence(sentimentAnswer)
				: confidence(ownerAnswer);

		return new Assessment(sentiment, owner, accused, againstManager, priority, confidence);
	}

	@Override
	public Choice chooseSupervisor(String text, String accusedDesignation, List<String> candidates) {
		return choose(text, "It is a complaint about a staff member whose role is " + accusedDesignation
				+ ". Which of these roles most directly supervises that person?", candidates);
	}

	@Override
	public Choice chooseNext(String text, String fromDesignation, List<String> candidates) {
		return choose(text, "It was given to a staff member whose role is " + fromDesignation
				+ ", who did not deal with it in time. Which of these more senior roles should deal with it now? "
				+ "Choose the one that leads the area the problem is in.", candidates);
	}

	private Choice choose(String text, String instruction, List<String> candidates) {
		Map<String, String> options = new LinkedHashMap<>();
		candidates.forEach((name) -> options.put(name, name));
		ChoiceQuestion question = ChoiceQuestion.builder()
			.text(CONTEXT + instruction)
			.options(options)
			.build();

		DecisionResponse response;
		try {
			response = this.model.call(text, Map.of(OWNER, question));
		}
		catch (RuntimeException ex) {
			throw new TriageUnavailableException("Jev could not be asked", ex);
		}
		ChoiceAnswer answer = answer(response, OWNER);
		return new Choice(offered(answer.getValue(), options), confidence(answer));
	}

	/** Each designation with its place in the hierarchy, lowest level first. */
	private static Map<String, String> describe(List<RoutingLevel> levels) {
		Map<String, String> designations = new LinkedHashMap<>();
		levels.stream()
			.sorted((a, b) -> Integer.compare(a.level(), b.level()))
			.forEach((level) -> level.designations()
				.forEach((name) -> designations.put(name,
						"Level " + level.level() + " (1 is the lowest, higher numbers lead the lower ones)")));
		return designations;
	}

	private static ChoiceAnswer answer(DecisionResponse response, String question) {
		if (response == null || !response.hasAnswer(question) || response.isRefused(question)) {
			throw new TriageUnavailableException("Jev gave no answer");
		}
		return response.getChoice(question);
	}

	private static String offered(String value, Map<String, String> designations) {
		if (value == null || !designations.containsKey(value)) {
			throw new TriageUnavailableException("Jev answered with something that was not offered");
		}
		return value;
	}

	private static <E extends Enum<E>> E parse(Class<E> type, String value) {
		for (E constant : type.getEnumConstants()) {
			if (constant.name().equals(value)) {
				return constant;
			}
		}
		throw new TriageUnavailableException("Jev answered with something that was not offered");
	}

	private static double confidence(ChoiceAnswer answer) {
		Double confidence = (answer.getConfidence() != null) ? answer.getConfidence() : answer.getProbability();
		return (confidence != null) ? Math.clamp(confidence, 0.0, 1.0) : 0.0;
	}

}
