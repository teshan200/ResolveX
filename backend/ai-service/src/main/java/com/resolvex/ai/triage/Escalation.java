package com.resolvex.ai.triage;

/**
 * Who a complaint goes to next. Both are null when there is no level above: the complaint is already at the top.
 *
 * @param confidence how sure the engine was, from 0 to 1; 1 when there was only one role to choose
 */
public record Escalation(String designation, Integer level, double confidence) {

	static final Escalation AT_THE_TOP = new Escalation(null, null, 1);

}
