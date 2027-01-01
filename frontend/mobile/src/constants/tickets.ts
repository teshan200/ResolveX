/**
 * How often an open list or ticket is loaded again. A new ticket may have to be claimed within
 * minutes, and an overdue one moves on by itself, so the screens do not wait for a tap.
 */
export const TICKETS_REFRESH_MS = 30000;
