import { useFocusEffect } from 'expo-router';
import { useCallback, useState } from 'react';

import { TICKETS_REFRESH_MS } from '@/constants/tickets';
import type { TicketStatusState } from '@/hooks/use-ticket';
import { useTicketsRepository } from '@/hooks/use-tickets-repository';
import type { TicketDetail } from '@/types/ticket';

/**
 * Loads one ticket, with its detail content, by id. It refreshes whenever the screen regains focus
 * (for example after claiming the ticket) and regularly while it is open, without showing the
 * loading state again.
 */
export function useTicketDetail(id: string | undefined) {
  const repository = useTicketsRepository();
  const [state, setState] = useState<{ status: TicketStatusState; ticket: TicketDetail | null }>({
    status: 'loading',
    ticket: null,
  });

  useFocusEffect(
    useCallback(() => {
      if (!id || !repository) {
        return;
      }
      let cancelled = false;
      const load = () => {
        repository
          .getTicketDetail(id)
          .then((ticket) => {
            if (!cancelled) {
              setState(ticket ? { status: 'ready', ticket } : { status: 'notFound', ticket: null });
            }
          })
          .catch(() => {
            if (!cancelled) {
              setState((current) =>
                current.status === 'ready' ? current : { status: 'error', ticket: null },
              );
            }
          });
      };
      load();
      const timer = setInterval(load, TICKETS_REFRESH_MS);
      return () => {
        cancelled = true;
        clearInterval(timer);
      };
    }, [id, repository]),
  );

  return id ? state : { status: 'notFound' as const, ticket: null };
}
