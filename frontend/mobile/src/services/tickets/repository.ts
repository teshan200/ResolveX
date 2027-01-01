import type {
  TicketDetail,
  TicketEscalationRequest,
  TicketProgressUpdate,
  TicketResolution,
  TicketSummary,
} from '@/types/ticket';

/**
 * Data-access contract for tickets. Screens only depend on this interface. Filtering and sorting
 * are done on the client for now; they can move server-side later by extending this contract.
 *
 * A rejection carries a message that can be shown to the staff member.
 */
export type TicketsRepository = {
  /** Every ticket assigned to the signed-in staff member. */
  listTickets(): Promise<TicketSummary[]>;
  /** One ticket, or null when it does not exist (or is not assigned to the staff member). */
  getTicket(id: string): Promise<TicketSummary | null>;
  /** One ticket with its description, escalation and timeline, or null when it does not exist. */
  getTicketDetail(id: string): Promise<TicketDetail | null>;
  /**
   * Submits a progress update. Resolving means the update was accepted; a rejection means it
   * was not saved.
   */
  updateProgress(id: string, update: TicketProgressUpdate): Promise<void>;
  /**
   * Claims an assigned ticket for the signed-in staff member. Resolving means the claim was
   * accepted; a rejection means the ticket does not exist or can no longer be claimed.
   */
  claimTicket(id: string): Promise<void>;
  /** Resolves the ticket. A rejection means it was not resolved. */
  resolveTicket(id: string, resolution: TicketResolution): Promise<void>;
  /**
   * Escalates a ticket the staff member is unable to resolve. Resolving means it was escalated;
   * a rejection means the ticket does not exist or can no longer be escalated.
   */
  escalateTicket(id: string, request: TicketEscalationRequest): Promise<void>;
};
