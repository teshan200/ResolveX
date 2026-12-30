package com.resolvex.ai.triage;

/** Reads one feedback. Behind an interface so the model can be changed, and so tests never call the real one. */
public interface TriageEngine {

	/**
	 * @throws TriageUnavailableException when no reading could be made; the caller keeps the feedback and tries later
	 */
	Assessment assess(TriageRequest request);

}
