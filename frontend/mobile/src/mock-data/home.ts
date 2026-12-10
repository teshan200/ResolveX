import type { HomeSummary } from '@/types/home';
import type { TicketSummary } from '@/types/ticket';
import { sortTickets } from '@/utils/tickets';

const URGENT_TICKET_COUNT = 3;

/** Development-only data mirroring the Figma "Home" screen. */
export function createMockHomeSummary(tickets: TicketSummary[]): HomeSummary {
  // "Most urgent" is the top of the open tickets, in the same order the Tickets screen uses.
  const openTickets = tickets.filter(
    (ticket) => ticket.status !== 'resolved' && ticket.status !== 'closed',
  );

  return {
    stats: { myOpen: 4, slaAtRisk: 1, escalated: 1 },
    urgentTickets: sortTickets(openTickets, 'priority').slice(0, URGENT_TICKET_COUNT),
  };
}
