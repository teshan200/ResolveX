package com.resolvex.ai.triage;

import java.util.ArrayList;
import java.util.List;

/** Answers with whatever a test tells it to, and remembers what it was asked. It calls nothing. */
public class FakeTriageEngine implements TriageEngine {

	private final List<TriageRequest> requests = new ArrayList<>();

	private Assessment answer = Assessment.praise(1);

	private boolean unavailable;

	public void willAnswer(Assessment next) {
		this.answer = next;
		this.unavailable = false;
	}

	public void willFail() {
		this.unavailable = true;
	}

	public List<TriageRequest> requests() {
		return this.requests;
	}

	@Override
	public Assessment assess(TriageRequest request) {
		this.requests.add(request);
		if (this.unavailable) {
			throw new TriageUnavailableException("The fake engine was told to fail");
		}
		return this.answer;
	}

}
