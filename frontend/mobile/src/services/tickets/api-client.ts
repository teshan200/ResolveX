/**
 * The signed-in staff member's own tickets, in ticket-service (`/api/v1/my-tickets`). The types
 * here are what the service sends; the screens use the ones in `types/ticket.ts`.
 */

import { apiConfig } from '@/constants/auth';

const REQUEST_TIMEOUT_MS = 15000;

const UNREACHABLE = 'We couldn’t reach the server. Check your connection and try again.';
const SIGN_IN_AGAIN = 'Your sign-in was not accepted. Please sign in again.';
const UNAVAILABLE = 'Something went wrong on our side. Please try again.';

/** ESCALATED means the ticket has moved on to someone else. */
export type ApiTicketStatus = 'ASSIGNED' | 'CLAIMED' | 'IN_PROGRESS' | 'ESCALATED' | 'RESOLVED';

export type ApiTicketPriority = 'CRITICAL' | 'HIGH' | 'MEDIUM' | 'NORMAL';

/** One ticket in the list. Every time is an ISO 8601 timestamp. */
export type ApiTicketSummary = {
  trackingCode: string;
  /** The start of what the customer wrote; null when they sent only a photo. */
  title: string | null;
  priority: ApiTicketPriority;
  status: ApiTicketStatus;
  branchName: string;
  /** Null when the complaint did not come from a known place, such as a table. */
  servicePoint: string | null;
  submittedAt: string;
  /** When this employee got the ticket. Both deadlines count from here. */
  assignedAt: string;
  claimedAt: string | null;
  /** The next three are null until the company's SLA policy is known. */
  claimDueAt: string | null;
  resolveDueAt: string | null;
  warnAtPercent: number | null;
};

export type ApiTicketEventKind =
  | 'CREATED'
  | 'ASSIGNED'
  | 'CLAIMED'
  | 'PROGRESS'
  | 'ESCALATED'
  | 'RESOLVED';

export type ApiTicketEvent = {
  id: number;
  kind: ApiTicketEventKind;
  /** Null when the system did it. */
  actor: string | null;
  byMe: boolean;
  note: string | null;
  at: string;
};

export type ApiTicketDetail = {
  ticket: ApiTicketSummary;
  description: string;
  /** How sure the AI was, from 0 to 1. */
  confidence: number | null;
  /** The designation this employee got the ticket for. */
  designation: string;
  /** Who got it after this employee. `name` is null while nobody there can take it. */
  escalatedTo: { name: string | null; designation: string; at: string } | null;
  /** Newest first. */
  history: ApiTicketEvent[];
};

/** The message can be shown to the staff member. */
export class TicketApiError extends Error {
  /** The HTTP status, or null when there was no answer. */
  readonly status: number | null;

  constructor(message: string, status: number | null) {
    super(message);
    this.name = 'TicketApiError';
    this.status = status;
  }
}

/** Every change answers the ticket as it stands afterwards. */
export type TicketsApi = {
  list(): Promise<ApiTicketSummary[]>;
  /** Null when the ticket does not exist or was never this employee's. */
  open(trackingCode: string): Promise<ApiTicketDetail | null>;
  claim(trackingCode: string): Promise<ApiTicketDetail>;
  updateProgress(
    trackingCode: string,
    update: { status: 'CLAIMED' | 'IN_PROGRESS'; note: string },
  ): Promise<ApiTicketDetail>;
  escalate(
    trackingCode: string,
    request: { reason: string; note: string },
  ): Promise<ApiTicketDetail>;
  resolve(trackingCode: string, resolution: { note: string }): Promise<ApiTicketDetail>;
};

/** The service explains a refused change (400, 404, 409) in words meant for the user. */
async function toError(response: Response): Promise<TicketApiError> {
  const { status } = response;
  if (status === 401) {
    return new TicketApiError(SIGN_IN_AGAIN, status);
  }
  if (status === 400 || status === 404 || status === 409) {
    try {
      const { message } = (await response.json()) as { message?: unknown };
      if (typeof message === 'string' && message !== '') {
        return new TicketApiError(message, status);
      }
    } catch {
      // Not our error format; fall through to the general message.
    }
  }
  return new TicketApiError(UNAVAILABLE, status);
}

export function createTicketsApi(accessToken: string): TicketsApi {
  async function call<T>(path: string, method: 'GET' | 'POST', body?: object): Promise<T> {
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS);
    try {
      const response = await fetch(`${apiConfig.ticketServiceUrl}/api/v1/my-tickets${path}`, {
        method,
        headers: {
          Accept: 'application/json',
          Authorization: `Bearer ${accessToken}`,
          ...(body ? { 'Content-Type': 'application/json' } : {}),
        },
        body: body ? JSON.stringify(body) : undefined,
        signal: controller.signal,
      });
      if (!response.ok) {
        throw await toError(response);
      }
      return (await response.json()) as T;
    } catch (error) {
      throw error instanceof TicketApiError ? error : new TicketApiError(UNREACHABLE, null);
    } finally {
      clearTimeout(timeout);
    }
  }

  const pathOf = (trackingCode: string) => `/${encodeURIComponent(trackingCode)}`;

  return {
    async list() {
      return (await call<{ tickets: ApiTicketSummary[] }>('', 'GET')).tickets;
    },
    async open(trackingCode) {
      try {
        return await call<ApiTicketDetail>(pathOf(trackingCode), 'GET');
      } catch (error) {
        if (error instanceof TicketApiError && error.status === 404) {
          return null;
        }
        throw error;
      }
    },
    claim: (trackingCode) => call(`${pathOf(trackingCode)}/claim`, 'POST'),
    updateProgress: (trackingCode, update) =>
      call(`${pathOf(trackingCode)}/progress`, 'POST', update),
    escalate: (trackingCode, request) =>
      call(`${pathOf(trackingCode)}/escalate`, 'POST', request),
    resolve: (trackingCode, resolution) =>
      call(`${pathOf(trackingCode)}/resolve`, 'POST', resolution),
  };
}
