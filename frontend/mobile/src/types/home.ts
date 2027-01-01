import type { TicketSummary } from '@/types/ticket';

export type HomeStats = {
  myOpen: number;
  /** Open tickets close to their deadline or past it. */
  slaAtRisk: number;
  escalated: number;
};

/** The ticket figures and open tickets on the Home screen. Who is signed in comes from the profile. */
export type HomeSummary = {
  stats: HomeStats;
  /** Tickets to claim or to finish, the most urgent first. Escalated ones are not here. */
  openTickets: TicketSummary[];
};
