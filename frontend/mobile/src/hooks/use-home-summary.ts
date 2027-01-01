import { useMemo } from 'react';

import { useTickets } from '@/hooks/use-tickets';
import { createHomeSummary } from '@/utils/home';

/** The Home screen's figures and open tickets, worked out from the staff member's tickets. */
export function useHomeSummary() {
  const { status, tickets, reload } = useTickets();
  const summary = useMemo(() => createHomeSummary(tickets), [tickets]);
  return { status, summary, reload };
}
