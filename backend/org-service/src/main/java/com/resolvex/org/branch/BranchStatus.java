package com.resolvex.org.branch;

/** Whether a branch is in use. The label is what the web app shows and sends. */
public enum BranchStatus {

	ACTIVE("Active"), INACTIVE("Inactive");

	private final String label;

	BranchStatus(String label) {
		this.label = label;
	}

	public String label() {
		return this.label;
	}

	/** The status for a label such as "Active", or null when it is not one of them. */
	public static BranchStatus fromLabel(String label) {
		for (BranchStatus status : values()) {
			if (status.label.equals(label)) {
				return status;
			}
		}
		return null;
	}

}
