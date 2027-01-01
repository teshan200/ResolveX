package com.resolvex.ai.triage;

import java.util.List;

/** Reads one feedback. Behind an interface so the model can be changed, and so tests never call the real one. */
public interface TriageEngine {

	/**
	 * @throws TriageUnavailableException when no reading could be made; the caller keeps the feedback and tries later
	 */
	Assessment assess(TriageRequest request);

	/**
	 * Picks who should handle a complaint about a member of staff, when the level above them has several
	 * designations.
	 *
	 * @param candidates two or more designations of one level
	 * @throws TriageUnavailableException when no reading could be made
	 */
	Choice chooseSupervisor(String text, String accusedDesignation, List<String> candidates);

	/**
	 * Picks who should take over a complaint that was not dealt with in time, when the next level up has several
	 * designations.
	 *
	 * @param candidates two or more designations of one level
	 * @throws TriageUnavailableException when no reading could be made
	 */
	Choice chooseNext(String text, String fromDesignation, List<String> candidates);

	/** One of the candidates, with how sure the engine is from 0 to 1. */
	record Choice(String designation, double confidence) {
	}

}
