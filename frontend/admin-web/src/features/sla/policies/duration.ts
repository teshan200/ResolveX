const MIN_MINUTES = 1
const MAX_MINUTES = 30 * 24 * 60

export const durationUnits = ['minutes', 'hours'] as const
export type DurationUnit = (typeof durationUnits)[number]

/** A time as the admin enters it: a whole number and a unit. */
export interface Duration {
  amount: string
  unit: DurationUnit
}

const unitMinutes: Record<DurationUnit, number> = { minutes: 1, hours: 60 }

export function toMinutes({ amount, unit }: Duration): number {
  return Number(amount) * unitMinutes[unit]
}

/** Whole hours are shown as hours, everything else as minutes. */
export function fromMinutes(minutes: number): Duration {
  return minutes % 60 === 0
    ? { amount: String(minutes / 60), unit: 'hours' }
    : { amount: String(minutes), unit: 'minutes' }
}

/** Returns an error message for a time, or null when valid. */
export function durationError(duration: Duration): string | null {
  const text = duration.amount.trim()
  if (!text) return 'Enter a time'
  if (!/^\d+$/.test(text)) return 'Use a whole number'
  const minutes = toMinutes(duration)
  if (minutes < MIN_MINUTES) return 'Must be at least 1 minute'
  if (minutes > MAX_MINUTES) return 'Must be 30 days or less'
  return null
}

/** One step up or down, kept inside the allowed range. An empty or unreadable box starts at 1. */
export function stepAmount({ amount, unit }: Duration, step: 1 | -1): string {
  const current = Math.trunc(Number(amount.trim() || 0)) || 0
  const max = MAX_MINUTES / unitMinutes[unit]
  return String(Math.min(max, Math.max(1, current + step)))
}

export const WARN_MIN = 50
export const WARN_MAX = 95

/** Returns an error message for the warn-at percentage, or null when valid. */
export function warnAtError(input: string): string | null {
  const text = input.trim()
  if (!text) return 'Enter a percentage'
  const match = /^(\d+)\s*%?$/.exec(text)
  if (!match) return 'Use a whole number, for example 80'
  const value = Number(match[1])
  if (value < WARN_MIN || value > WARN_MAX) return `Enter a value from ${WARN_MIN}% to ${WARN_MAX}%`
  return null
}

/** Numeric value of a warn-at field such as "80 %". Returns null when it is not a number. */
export function parseWarnAt(input: string): number | null {
  const match = /^(\d+)\s*%?$/.exec(input.trim())
  return match ? Number(match[1]) : null
}
