export type TicketPriority = 'critical' | 'high' | 'medium' | 'normal';

export type TicketStatus =
  | 'assigned'
  | 'claimed'
  | 'inProgress'
  | 'escalated'
  | 'resolved'
  | 'closed';

export type SlaState = 'onTrack' | 'warning' | 'breached';

/** What has to be done by when: claiming the ticket first, then resolving it. */
export type TicketDeadline = {
  kind: 'claim' | 'resolve';
  /** ISO 8601 timestamps. */
  startsAt: string;
  dueAt: string;
  /** Share of the time that may pass before staff are warned. */
  warnAtPercent: number;
};

/** The statuses a staff member can move a ticket between on the "Update progress" screen. */
export type ProgressStatus = Extract<TicketStatus, 'claimed' | 'inProgress'>;

/** What the "Update progress" form submits. */
export type TicketProgressUpdate = {
  status: ProgressStatus;
  /** What the staff member did. Optional, up to 250 characters. */
  note: string;
};

/** A photo or PDF picked on the "Add evidence" screen. */
export type EvidenceFile = {
  id: string;
  name: string;
  /** Local file URI on the device. */
  uri: string;
  mimeType: string;
  sizeBytes: number;
};

/** What the "Add evidence" form submits. */
export type TicketEvidence = {
  files: EvidenceFile[];
  /** Optional, shown with the files. */
  caption: string;
};

/** What the "Resolve ticket" form submits when the outcome is "Resolved". */
export type TicketResolution = {
  /** How it was resolved. Kept in the ticket's history. */
  note: string;
};

/** What the "Resolve ticket" form submits when the outcome is "Unable to resolve". */
export type TicketEscalationRequest = {
  reason: string;
  /** What happened. Goes to the person the ticket is escalated to. */
  note: string;
};

export type TicketTimelineEventKind =
  | 'created'
  | 'assigned'
  | 'claimed'
  | 'progress'
  | 'escalated'
  | 'resolved';

export type TicketTimelineEvent = {
  id: string;
  kind: TicketTimelineEventKind;
  /** Who did it, e.g. "you" or "ResolveX". */
  actor: string;
  /** ISO 8601 timestamp. */
  at: string;
  detail?: string;
};

export type TicketEscalation = {
  /** Who has the ticket now. Null while nobody there can take it. */
  name: string | null;
  designation: string;
  /** ISO 8601 timestamp. */
  at: string;
  /** True when this staff member passed it on, false when a deadline was missed. */
  byMe: boolean;
};

/** The ticket fields shown on list cards. */
export type TicketSummary = {
  id: string;
  /** Human-readable reference, e.g. "RX-7K2MPQ4T". */
  ticketNumber: string;
  title: string;
  priority: TicketPriority;
  status: TicketStatus;
  branchName: string;
  /** e.g. "Table 7". Null when the complaint did not come from a known place. */
  servicePoint: string | null;
  /** ISO 8601 timestamp. Used for "Newest" / "Oldest" sorting. */
  createdAt: string;
  /**
   * Null when nothing is left to time, or while the company's SLA policy is not known. See
   * `getSla` for how it stands at a moment.
   */
  deadline: TicketDeadline | null;
};

export type TicketGuest = {
  name: string;
  notification: string;
  photoCount: number;
};

/** What the ticket detail screen shows besides the list-card fields. */
export type TicketDetailContent = {
  /** The customer's complaint. */
  description: string;
  category?: string;
  aiConfidence?: number;
  guest?: TicketGuest;
  orderRef?: string;
  assignedTo?: string;
  /** ISO 8601 timestamp, or null while it is not known. */
  resolveDueAt: string | null;
  /** Present when the ticket has been escalated. */
  escalation?: TicketEscalation;
  /** Newest first. */
  timeline: TicketTimelineEvent[];
};

export type TicketDetail = TicketSummary & TicketDetailContent;
