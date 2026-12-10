import type { TicketSummary } from '@/types/ticket';

export type HomeStats = {
  myOpen: number;
  slaAtRisk: number;
  escalated: number;
};

/** The ticket figures on the Home screen. Who is signed in comes from the profile. */
export type HomeSummary = {
  stats: HomeStats;
  urgentTickets: TicketSummary[];
};
