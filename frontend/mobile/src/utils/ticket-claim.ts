import type { TicketSummary } from '@/types/ticket';

export const RESOLVE_SLA_PHASE = 'Resolve within';

export function canClaimTicket(ticket: TicketSummary): boolean {
  return ticket.status === 'assigned' && ticket.sla?.state !== 'breached';
}
