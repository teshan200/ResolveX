import type { SlaState, TicketDeadline } from '@/types/ticket';

export type Sla = {
  state: SlaState;
  /** Text shown in the timer pill: "08:42 left", or "−05:28" when it is overdue. */
  label: string;
  elapsedSeconds: number;
  totalSeconds: number;
};

/** "08:42" under an hour, "1:24:10" from an hour up. */
export function formatClock(totalSeconds: number): string {
  const seconds = Math.max(0, Math.round(totalSeconds));
  const hours = Math.floor(seconds / 3600);
  const pad = (value: number) => String(value).padStart(2, '0');
  const minutesAndSeconds = `${pad(Math.floor(seconds / 60) % 60)}:${pad(seconds % 60)}`;
  return hours > 0 ? `${hours}:${minutesAndSeconds}` : minutesAndSeconds;
}

/** How a deadline stands at a moment, given in milliseconds since the epoch. */
export function getSla(deadline: TicketDeadline, now: number): Sla {
  const start = new Date(deadline.startsAt).getTime();
  const totalSeconds = (new Date(deadline.dueAt).getTime() - start) / 1000;
  const elapsedSeconds = Math.max(0, (now - start) / 1000);
  const left = totalSeconds - elapsedSeconds;
  const warn = elapsedSeconds * 100 >= totalSeconds * deadline.warnAtPercent;
  return {
    state: left <= 0 ? 'breached' : warn ? 'warning' : 'onTrack',
    label: left > 0 ? `${formatClock(left)} left` : `−${formatClock(-left)}`,
    elapsedSeconds,
    totalSeconds,
  };
}

/** Null when the ticket has no deadline. */
export function getSlaState(
  { deadline }: { deadline: TicketDeadline | null },
  now: number,
): SlaState | null {
  return deadline ? getSla(deadline, now).state : null;
}
