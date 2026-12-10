import { DEFAULT_SLA_POLICY } from '@/utils/sla-policy';
import type { SlaPolicy } from '@/utils/sla-policy';

/**
 * The SLA policy for the signed-in staff member's branch. Dummy data: it returns the company
 * defaults. Replace with the branch manager's values once that API exists.
 */
export function getSlaPolicy(): SlaPolicy {
  return DEFAULT_SLA_POLICY;
}
