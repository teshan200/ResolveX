import type { TicketSummary } from '@/types/ticket';

export function canClaimTicket(ticket: TicketSummary): boolean {
  return ticket.status === 'assigned';
}
