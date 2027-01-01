import { useFocusEffect } from 'expo-router';
import { useCallback, useState } from 'react';

import { useTicketsRepository } from '@/hooks/use-tickets-repository';
import type { TicketSummary } from '@/types/ticket';

export type TicketsStatus = 'loading' | 'ready' | 'error';

/** A new ticket may have to be claimed within minutes, so the list does not wait for a tap. */
const REFRESH_MS = 30000;

/**
 * Loads the staff member's tickets for the Home and Tickets screens. It refreshes whenever the
 * screen regains focus (for example after returning from "Update progress") and regularly while it
 * is open, without showing the loading state again.
 */
export function useTickets() {
  const repository = useTicketsRepository();
  const [status, setStatus] = useState<TicketsStatus>('loading');
  const [tickets, setTickets] = useState<TicketSummary[]>([]);

  const fetchTickets = useCallback(
    async (isCancelled: () => boolean) => {
      if (!repository) {
        return;
      }
      try {
        const result = await repository.listTickets();
        if (!isCancelled()) {
          setTickets(result);
          setStatus('ready');
        }
      } catch {
        if (!isCancelled()) {
          // A failed background refresh keeps showing the tickets already loaded.
          setStatus((current) => (current === 'ready' ? current : 'error'));
        }
      }
    },
    [repository],
  );

  useFocusEffect(
    useCallback(() => {
      let cancelled = false;
      void fetchTickets(() => cancelled);
      const timer = setInterval(() => void fetchTickets(() => cancelled), REFRESH_MS);
      return () => {
        cancelled = true;
        clearInterval(timer);
      };
    }, [fetchTickets]),
  );

  const reload = useCallback(() => {
    setStatus('loading');
    void fetchTickets(() => false);
  }, [fetchTickets]);

  return { status, tickets, reload };
}
