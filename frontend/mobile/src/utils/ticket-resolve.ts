export type ResolveOutcome = 'resolved' | 'unableToResolve';

export const RESOLVE_NOTE_MAX_LENGTH = 500;

/** The reason options in the dropdown. The design shows only the first; "Other" is a catch-all. */
export const ESCALATION_REASONS = ['Needs a management decision', 'Other'] as const;

/** A note is required before a resolution or escalation can be submitted. */
export function canSubmitResolve(note: string): boolean {
  return note.trim() !== '';
}
