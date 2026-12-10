import { createMockHomeSummary } from '@/mock-data/home';
import { ticketsRepository } from '@/services/tickets';
import type { TicketsRepository } from '@/services/tickets/repository';

import type { HomeRepository } from './repository';

export function createMockHomeRepository(
  tickets: TicketsRepository = ticketsRepository,
): HomeRepository {
  return {
    async getSummary() {
      return createMockHomeSummary(await tickets.listTickets());
    },
  };
}
