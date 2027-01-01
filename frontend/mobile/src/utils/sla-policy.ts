import type { SlaState } from '@/types/ticket';

/** "08:42" under an hour, "1:24:10" from an hour up. */
export function formatClock(totalSeconds: number): string {
  const seconds = Math.max(0, Math.round(totalSeconds));
  const hours = Math.floor(seconds / 3600);
  const pad = (value: number) => String(value).padStart(2, '0');
  const minutesAndSeconds = `${pad(Math.floor(seconds / 60) % 60)}:${pad(seconds % 60)}`;
  return hours > 0 ? `${hours}:${minutesAndSeconds}` : minutesAndSeconds;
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
