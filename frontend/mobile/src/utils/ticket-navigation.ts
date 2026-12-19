import { router } from 'expo-router';

import type { TicketActionId } from '@/components/tickets/ticket-card';
import type { TicketSummary } from '@/types/ticket';

// Used by Home and Tickets. `withAnchor` loads the Tickets list underneath when the Tickets tab
// hasn't been opened yet, so the tab isn't left with only the ticket screen.
const OPTIONS = { withAnchor: true };

export const openTicket = (ticket: TicketSummary) =>
  router.push({ pathname: '/tickets/[id]', params: { id: ticket.id } }, OPTIONS);

export const TICKET_ACTION_HANDLERS: Partial<
  Record<TicketActionId, (ticket: TicketSummary) => void>
> = {
  claim: (ticket) =>
    router.push({ pathname: '/tickets/[id]/claim', params: { id: ticket.id } }, OPTIONS),
  update: (ticket) =>
    router.push({ pathname: '/tickets/[id]/update-progress', params: { id: ticket.id } }, OPTIONS),
  resolve: (ticket) =>
    router.push({ pathname: '/tickets/[id]/resolve', params: { id: ticket.id } }, OPTIONS),
};
