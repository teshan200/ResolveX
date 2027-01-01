import type { TicketPriority, TicketSlaDetail, TicketSummary } from '@/types/ticket';
import { formatDuration } from '@/utils/sla-policy';
import type { SlaTarget } from '@/utils/sla-policy';

export const RESOLVE_SLA_PHASE = 'Resolve within';

const PRIORITY_NAMES: Record<TicketPriority, string> = {
  critical: 'Critical',
  high: 'High',
  medium: 'Medium',
  normal: 'Normal',
};

/** e.g. "High · 15m ack / 45m fix". */
export function formatSlaPolicy(priority: TicketPriority, target: SlaTarget): string {
  const ack = formatDuration(target.acknowledgeMinutes);
  const fix = formatDuration(target.resolveMinutes);
  return `${PRIORITY_NAMES[priority]} · ${ack} ack / ${fix} fix`;
}

/** The resolution timer that replaces the acknowledgement one when a ticket is claimed. */
export function createResolveSla(
  priority: TicketPriority,
  target: SlaTarget,
  elapsedSeconds = 0,
): TicketSlaDetail {
  return {
    phase: RESOLVE_SLA_PHASE,
    elapsedSeconds,
    totalSeconds: target.resolveMinutes * 60,
    escalatesTo: 'Supervisor',
    policy: formatSlaPolicy(priority, target),
  };
}

export function canClaimTicket(ticket: TicketSummary): boolean {
  return ticket.status === 'assigned' && ticket.sla?.state !== 'breached';
}

/**
 * `totalSeconds` is the full length of the SLA phase being timed (the countdown is
 * `totalSeconds - elapsedSeconds`), so it is only the acknowledgement duration while that phase
 * is the acknowledgement one. Otherwise the policy's target is used.
 */
export function formatAckSla(target: SlaTarget, slaDetail?: TicketSlaDetail): string {
  let minutes = target.acknowledgeMinutes;
  if (slaDetail && /^acknowledge/i.test(slaDetail.phase)) {
    const { totalSeconds } = slaDetail;
    if (Number.isFinite(totalSeconds) && totalSeconds > 0 && totalSeconds % 60 === 0) {
      minutes = totalSeconds / 60;
    }
  }
  return `${minutes}-minute acknowledgement SLA`;
}
