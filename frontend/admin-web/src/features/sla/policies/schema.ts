import { z } from 'zod'
import type { SlaPolicy } from '../../../services/slaPolicyService'
import { durationError, parseDuration, parseWarnAt, warnAtError } from './duration'

export const policyPriorities = ['Critical', 'High', 'Medium', 'Normal'] as const

const policyRowSchema = z
  .object({
    priority: z.enum(policyPriorities),
    acknowledge: z.string(),
    resolve: z.string(),
    warnAt: z.string(),
  })
  .superRefine((row, ctx) => {
    const ackError = durationError(row.acknowledge)
    const resolveError = durationError(row.resolve)
    const warnError = warnAtError(row.warnAt)

    if (ackError) ctx.addIssue({ code: 'custom', path: ['acknowledge'], message: ackError })
    if (resolveError) ctx.addIssue({ code: 'custom', path: ['resolve'], message: resolveError })
    if (warnError) ctx.addIssue({ code: 'custom', path: ['warnAt'], message: warnError })

    if (!ackError && !resolveError) {
      const ack = parseDuration(row.acknowledge) ?? 0
      const resolve = parseDuration(row.resolve) ?? 0
      if (resolve <= ack) {
        ctx.addIssue({
          code: 'custom',
          path: ['resolve'],
          message: 'Resolve time must be longer than acknowledge time',
        })
      }
    }
  })

export const slaPoliciesSchema = z.object({
  policies: z.array(policyRowSchema).length(policyPriorities.length),
})

export type SlaPoliciesFormValues = z.infer<typeof slaPoliciesSchema>

/** "45 min", "2 h": whole hours are shown as hours. */
function formatMinutes(minutes: number) {
  return minutes % 60 === 0 ? `${minutes / 60} h` : `${minutes} min`
}

/** The saved targets as the text the inputs show. */
export function toFormValues(policies: SlaPolicy[]): SlaPoliciesFormValues {
  return {
    policies: policies.map((p) => ({
      priority: p.priority,
      acknowledge: formatMinutes(p.acknowledgeMinutes),
      resolve: formatMinutes(p.resolveMinutes),
      warnAt: `${p.warnAtPercent} %`,
    })),
  }
}

/** What to send back. Only call it with values that passed the schema. */
export function toPolicies(values: SlaPoliciesFormValues): SlaPolicy[] {
  return values.policies.map((row) => ({
    priority: row.priority,
    acknowledgeMinutes: parseDuration(row.acknowledge) ?? 0,
    resolveMinutes: parseDuration(row.resolve) ?? 0,
    warnAtPercent: parseWarnAt(row.warnAt) ?? 0,
  }))
}
