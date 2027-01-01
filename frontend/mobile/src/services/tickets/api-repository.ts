/** The signed-in staff member's tickets, kept by ticket-service. */

import type {
  TicketDeadline,
  TicketDetail,
  TicketPriority,
  TicketStatus,
  TicketSummary,
  TicketTimelineEvent,
  TicketTimelineEventKind,
} from '@/types/ticket';

import { createTicketsApi } from './api-client';
import type {
  ApiTicketEvent,
  ApiTicketEventKind,
  ApiTicketPriority,
  ApiTicketStatus,
  ApiTicketSummary,
} from './api-client';
import type { TicketsRepository } from './repository';

const PRIORITY: Record<ApiTicketPriority, TicketPriority> = {
  CRITICAL: 'critical',
  HIGH: 'high',
  MEDIUM: 'medium',
  NORMAL: 'normal',
};

const STATUS: Record<ApiTicketStatus, TicketStatus> = {
  ASSIGNED: 'assigned',
  CLAIMED: 'claimed',
  IN_PROGRESS: 'inProgress',
  ESCALATED: 'escalated',
  RESOLVED: 'resolved',
};

const EVENT_KIND: Record<ApiTicketEventKind, TicketTimelineEventKind> = {
  CREATED: 'created',
  ASSIGNED: 'assigned',
  CLAIMED: 'claimed',
  PROGRESS: 'progress',
  ESCALATED: 'escalated',
  RESOLVED: 'resolved',
};

/** Both deadlines count from when the staff member got the ticket, also after claiming it. */
function toDeadline(ticket: ApiTicketSummary): TicketDeadline | null {
  if (ticket.status === 'ESCALATED' || ticket.status === 'RESOLVED') {
    return null;
  }
  const kind = ticket.status === 'ASSIGNED' ? 'claim' : 'resolve';
  const dueAt = kind === 'claim' ? ticket.claimDueAt : ticket.resolveDueAt;
  if (dueAt === null || ticket.warnAtPercent === null) {
    return null;
  }
  return { kind, startsAt: ticket.assignedAt, dueAt, warnAtPercent: ticket.warnAtPercent };
}

function toTimelineEvent(event: ApiTicketEvent): TicketTimelineEvent {
  return {
    id: String(event.id),
    kind: EVENT_KIND[event.kind],
    actor: event.byMe ? 'you' : (event.actor ?? 'ResolveX'),
    at: event.at,
    ...(event.note !== null ? { detail: event.note } : {}),
  };
}

function toSummary(ticket: ApiTicketSummary): TicketSummary {
  return {
    id: ticket.trackingCode,
    ticketNumber: ticket.trackingCode,
    title: ticket.title ?? 'Photo complaint',
    priority: PRIORITY[ticket.priority],
    status: STATUS[ticket.status],
    branchName: ticket.branchName,
    servicePoint: ticket.servicePoint,
    createdAt: ticket.submittedAt,
    deadline: toDeadline(ticket),
  };
}

export function createApiTicketsRepository(accessToken: string): TicketsRepository {
  const api = createTicketsApi(accessToken);

  async function getTicketDetail(id: string): Promise<TicketDetail | null> {
    const detail = await api.open(id);
    if (!detail) {
      return null;
    }
    const summary = toSummary(detail.ticket);
    return {
      ...summary,
      // A short complaint is already shown in full as the title.
      description: detail.description.trim() === summary.title ? '' : detail.description,
      ...(detail.confidence !== null
        ? { aiConfidence: Math.round(detail.confidence * 100) }
        : {}),
      resolveDueAt: summary.deadline ? detail.ticket.resolveDueAt : null,
      ...(detail.escalatedTo
        ? {
            escalation: {
              ...detail.escalatedTo,
              byMe: detail.history.find((event) => event.kind === 'ESCALATED')?.byMe ?? false,
            },
          }
        : {}),
      timeline: detail.history.map(toTimelineEvent),
    };
  }

  return {
    async listTickets() {
      return (await api.list()).map(toSummary);
    },
    getTicket: getTicketDetail,
    getTicketDetail,
    async claimTicket(id) {
      await api.claim(id);
    },
    async updateProgress(id, { status, note }) {
      await api.updateProgress(id, {
        status: status === 'inProgress' ? 'IN_PROGRESS' : 'CLAIMED',
        note,
      });
    },
    async resolveTicket(id, resolution) {
      await api.resolve(id, resolution);
    },
    async escalateTicket(id, request) {
      await api.escalate(id, request);
    },
  };
}
