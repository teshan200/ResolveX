/** The signed-in staff member. A null field is one the company has not set. */
export type StaffDetails = {
  fullName: string;
  /** e.g. "Waiter / Waitress". */
  designation: string | null;
  level: number | null;
  branchName: string | null;
};

export type ProfileData = {
  staff: StaffDetails;
};
