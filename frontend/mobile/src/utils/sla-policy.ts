import type { SlaState, TicketPriority } from '@/types/ticket';

export type SlaTarget = {
  acknowledgeMinutes: number;
  resolveMinutes: number;
  /** Share of a target that has passed when staff are warned (50–95). */
  warnAtPercent: number;
};

export type SlaPolicy = Record<TicketPriority, SlaTarget>;

/** Company defaults from the "SLA policies" screen. A branch manager can override them. */
export const DEFAULT_SLA_POLICY: SlaPolicy = {
  critical: { acknowledgeMinutes: 5, resolveMinutes: 30, warnAtPercent: 60 },
  high: { acknowledgeMinutes: 15, resolveMinutes: 45, warnAtPercent: 80 },
  medium: { acknowledgeMinutes: 30, resolveMinutes: 2 * 60, warnAtPercent: 80 },
  normal: { acknowledgeMinutes: 60, resolveMinutes: 8 * 60, warnAtPercent: 90 },
};

/** "08:42" under an hour, "1:24:10" from an hour up. */
export function formatClock(totalSeconds: number): string {
  const seconds = Math.max(0, Math.round(totalSeconds));
  const hours = Math.floor(seconds / 3600);
  const pad = (value: number) => String(value).padStart(2, '0');
  const minutesAndSeconds = `${pad(Math.floor(seconds / 60) % 60)}:${pad(seconds % 60)}`;
  return hours > 0 ? `${hours}:${minutesAndSeconds}` : minutesAndSeconds;
}

/** "45m", "2h" or "1h 30m". */
export function formatDuration(minutes: number): string {
  const hours = Math.floor(minutes / 60);
  const rest = minutes % 60;
  if (hours === 0) {
    return `${rest}m`;
  }
  return rest === 0 ? `${hours}h` : `${hours}h ${rest}m`;
}

export function getSlaState(
  elapsedSeconds: number,
  totalSeconds: number,
  warnAtPercent: number,
): SlaState {
  if (elapsedSeconds >= totalSeconds) {
    return 'breached';
  }
  return elapsedSeconds * 100 >= totalSeconds * warnAtPercent ? 'warning' : 'onTrack';
}
