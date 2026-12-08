package com.resolvex.org.employee;

/** Whether an employee's account is in use. The label is what the web app shows and sends. */
public enum EmployeeStatus {

	ACTIVE("Active"), INACTIVE("Inactive");

	private final String label;

	EmployeeStatus(String label) {
		this.label = label;
	}

	public String label() {
		return this.label;
	}

	/** The status for a label such as "Active", or null when it is not one of them. */
	public static EmployeeStatus fromLabel(String label) {
		for (EmployeeStatus status : values()) {
			if (status.label.equals(label)) {
				return status;
			}
		}
		return null;
	}

}
