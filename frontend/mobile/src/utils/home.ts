import type { HomeSummary } from '@/types/home';
import type { TicketSummary } from '@/types/ticket';
import { isOpenTicket, sortTickets } from '@/utils/tickets';

export function createHomeSummary(tickets: readonly TicketSummary[]): HomeSummary {
  const openTickets = sortTickets(tickets.filter(isOpenTicket), 'priority');
  return {
    stats: {
      myOpen: openTickets.length,
      slaAtRisk: openTickets.filter(
        ({ sla }) => sla?.state === 'warning' || sla?.state === 'breached',
      ).length,
      escalated: tickets.filter((ticket) => ticket.status === 'escalated').length,
    },
    openTickets,
  };
}

/** "Good morning" / "Good afternoon" / "Good evening" for the given time. */
export function getGreeting(now: Date = new Date()): string {
  const hour = now.getHours();
  if (hour < 12) return 'Good morning';
  if (hour < 17) return 'Good afternoon';
  return 'Good evening';
}
