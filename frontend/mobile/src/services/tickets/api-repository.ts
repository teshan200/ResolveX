/** The signed-in staff member's tickets, kept by ticket-service. */

import type {
  TicketDetail,
  TicketPriority,
  TicketSla,
  TicketStatus,
  TicketSummary,
} from '@/types/ticket';
import { formatClock, getSlaState } from '@/utils/sla-policy';

import { createTicketsApi } from './api-client';
import type { ApiTicketPriority, ApiTicketStatus, ApiTicketSummary } from './api-client';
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

/**
 * The deadline that counts now: claiming the ticket first, then resolving it. Null when nothing is
 * left to time, or while the company's SLA policy is not known.
 */
function toSla(ticket: ApiTicketSummary, now: number): TicketSla | null {
  if (ticket.status === 'ESCALATED' || ticket.status === 'RESOLVED') {
    return null;
  }
  const dueAt = ticket.status === 'ASSIGNED' ? ticket.claimDueAt : ticket.resolveDueAt;
  if (dueAt === null || ticket.warnAtPercent === null) {
    return null;
  }
  const start = new Date(ticket.assignedAt).getTime();
  const due = new Date(dueAt).getTime();
  const left = (due - now) / 1000;
  return {
    state: getSlaState((now - start) / 1000, (due - start) / 1000, ticket.warnAtPercent),
    label: left > 0 ? `${formatClock(left)} left` : `−${formatClock(-left)}`,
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
    sla: toSla(ticket, Date.now()),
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
      timeline: [],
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
