import { z } from 'zod'
import type { SlaPolicy } from '../../../services/slaPolicyService'
import { durationError, durationUnits, fromMinutes, parseWarnAt, toMinutes, warnAtError } from './duration'

export const policyPriorities = ['Critical', 'High', 'Medium', 'Normal'] as const

const durationSchema = z.object({ amount: z.string(), unit: z.enum(durationUnits) })

const policyRowSchema = z
  .object({
    priority: z.enum(policyPriorities),
    acknowledge: durationSchema,
    resolve: durationSchema,
    warnAt: z.string(),
  })
  .superRefine((row, ctx) => {
    const ackError = durationError(row.acknowledge)
    const resolveError = durationError(row.resolve)
    const warnError = warnAtError(row.warnAt)

    if (ackError) ctx.addIssue({ code: 'custom', path: ['acknowledge', 'amount'], message: ackError })
    if (resolveError) ctx.addIssue({ code: 'custom', path: ['resolve', 'amount'], message: resolveError })
    if (warnError) ctx.addIssue({ code: 'custom', path: ['warnAt'], message: warnError })

    if (!ackError && !resolveError) {
      if (toMinutes(row.resolve) <= toMinutes(row.acknowledge)) {
        ctx.addIssue({
          code: 'custom',
          path: ['resolve', 'amount'],
          message: 'Resolve time must be longer than acknowledge time',
        })
      }
    }
  })

export const slaPoliciesSchema = z.object({
  policies: z.array(policyRowSchema).length(policyPriorities.length),
})

export type SlaPoliciesFormValues = z.infer<typeof slaPoliciesSchema>

/** The saved targets as the inputs show them. */
export function toFormValues(policies: SlaPolicy[]): SlaPoliciesFormValues {
  return {
    policies: policies.map((p) => ({
      priority: p.priority,
      acknowledge: fromMinutes(p.acknowledgeMinutes),
      resolve: fromMinutes(p.resolveMinutes),
      warnAt: `${p.warnAtPercent} %`,
    })),
  }
}

/** What to send back. Only call it with values that passed the schema. */
export function toPolicies(values: SlaPoliciesFormValues): SlaPolicy[] {
  return values.policies.map((row) => ({
    priority: row.priority,
    acknowledgeMinutes: toMinutes(row.acknowledge),
    resolveMinutes: toMinutes(row.resolve),
    warnAtPercent: parseWarnAt(row.warnAt) ?? 0,
  }))
}
