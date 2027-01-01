import { createMockTicketsRepository } from './mock-repository';

// Only for changing a ticket, until those actions use the real API. Reading already does: see
// hooks/use-tickets-repository.ts.
export const ticketsRepository = createMockTicketsRepository();
