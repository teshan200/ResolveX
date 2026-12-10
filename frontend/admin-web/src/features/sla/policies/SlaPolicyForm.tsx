import { useEffect, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { Check, CircleCheck, Clock, Info, Timer } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { AlertBanner, Button, Input, PriorityBadge } from '../../../components/ui'
import { ApiError } from '../../../services/api'
import { getSlaPolicies, saveSlaPolicies } from '../../../services/slaPolicyService'
import { WARN_MAX, WARN_MIN, parseWarnAt } from './duration'
import { policyPriorities, slaPoliciesSchema, toFormValues, toPolicies } from './schema'
import type { SlaPoliciesFormValues } from './schema'

const allowedRange = `Allowed range: ${WARN_MIN}–${WARN_MAX}%.`
const defaultNote = `Staff get an SLA warning when this share of the acknowledge/resolve target has passed. ${allowedRange}`

const headCell = 'h-10 border-b border-line bg-canvas px-4 text-xs leading-4 font-semibold text-content-secondary'
const bodyCell = 'h-[61px] border-b border-line-subtle px-4'
const noWrap = '[&_p]:whitespace-nowrap'

/** The service names a field "High.resolveMinutes"; the form calls that input "resolve". */
const serverFields = {
  acknowledgeMinutes: 'acknowledge',
  resolveMinutes: 'resolve',
  warnAtPercent: 'warnAt',
} as const

const messageOf = (error: unknown) =>
  error instanceof Error ? error.message : 'Something went wrong. Please try again.'

function describeWarnChanges(before: SlaPoliciesFormValues, after: SlaPoliciesFormValues) {
  return after.policies.flatMap((row, i) => {
    const was = parseWarnAt(before.policies[i].warnAt)
    const now = parseWarnAt(row.warnAt)
    return was !== null && now !== null && was !== now
      ? [{ priority: row.priority, was, now }]
      : []
  })
}

export function SlaPolicyForm() {
  /** The values as sla-service has them. Null until they have loaded. */
  const [savedValues, setSavedValues] = useState<SlaPoliciesFormValues | null>(null)
  const [savedNote, setSavedNote] = useState<string | null>(null)
  const [toast, setToast] = useState<string | null>(null)
  const [loadProblem, setLoadProblem] = useState<string | null>(null)
  const [saveProblem, setSaveProblem] = useState<string | null>(null)
  const [attempt, setAttempt] = useState(0)

  const {
    register,
    handleSubmit,
    reset,
    setError,
    formState: { errors, isDirty, isSubmitting },
  } = useForm<SlaPoliciesFormValues>({
    resolver: zodResolver(slaPoliciesSchema),
  })

  useEffect(() => {
    let current = true
    getSlaPolicies()
      .then((policies) => {
        if (!current) return
        const values = toFormValues(policies)
        reset(values)
        setSavedValues(values)
        setLoadProblem(null)
      })
      .catch((error: unknown) => {
        if (current) setLoadProblem(messageOf(error))
      })
    return () => {
      current = false
    }
  }, [attempt, reset])

  useEffect(() => {
    if (!toast) return
    const id = setTimeout(() => setToast(null), 4000)
    return () => clearTimeout(id)
  }, [toast])

  const onSubmit = async (values: SlaPoliciesFormValues) => {
    if (!savedValues) return
    setSaveProblem(null)
    setSavedNote(null)
    setToast(null)
    let stored: SlaPoliciesFormValues
    try {
      stored = toFormValues(await saveSlaPolicies(toPolicies(values)))
    } catch (error) {
      let shown = false
      if (error instanceof ApiError) {
        for (const [key, message] of Object.entries(error.fieldErrors)) {
          const [priority, field] = key.split('.')
          const index = policyPriorities.findIndex((p) => p === priority)
          if (index >= 0 && field in serverFields) {
            setError(`policies.${index}.${serverFields[field as keyof typeof serverFields]}`, { message })
            shown = true
          }
        }
      }
      if (!shown) setSaveProblem(messageOf(error))
      return
    }
    const changes = describeWarnChanges(savedValues, stored)
    setSavedValues(stored)
    reset(stored)
    setSavedNote(
      changes.length
        ? `Saved just now · ${changes.map((c) => `${c.priority} warns at ${c.now}% (was ${c.was}%)`).join(', ')}. ${allowedRange}`
        : `Saved just now. ${allowedRange}`,
    )
    setToast(
      changes.length
        ? `SLA policies saved · ${changes[0].priority} warns at ${changes[0].now}%`
        : 'SLA policies saved',
    )
  }

  return (
    <form
      onSubmit={handleSubmit(onSubmit)}
      noValidate
      aria-label="SLA policies"
      className="flex flex-col gap-6"
    >
      <header className="flex flex-wrap items-center gap-4">
        <div className="flex min-w-64 flex-1 flex-col gap-1">
          <h1 className="text-2xl leading-8 font-semibold tracking-[-0.12px]">SLA policies</h1>
          <p className="text-sm leading-5 text-content-secondary">
            Acknowledgement and resolution targets for each complaint priority.
          </p>
        </div>
        <div className="flex gap-3">
          <Button
            variant="outline"
            className="font-semibold!"
            disabled={!savedValues || isSubmitting}
            onClick={() => {
              if (savedValues) reset(savedValues)
              setSavedNote(null)
              setSaveProblem(null)
            }}
          >
            Cancel
          </Button>
          <Button type="submit" className="font-semibold!" disabled={!savedValues || isSubmitting}>
            <Check size={18} aria-hidden />
            Save changes
          </Button>
        </div>
      </header>

      {loadProblem && (
        <AlertBanner
          title="Couldn’t load SLA policies"
          description={loadProblem}
          action="Try again"
          onAction={() => {
            setLoadProblem(null)
            setAttempt((n) => n + 1)
          }}
        />
      )}
      {saveProblem && <AlertBanner title="Couldn’t save SLA policies" description={saveProblem} />}

      <div className="overflow-hidden rounded-xl border border-line bg-surface">
        <div className="flex items-center gap-3 border-b border-line-subtle px-5 py-4">
          <Timer size={18} className="shrink-0 text-content" aria-hidden />
          <div>
            <h2 className="text-base leading-6 font-semibold">Targets by priority</h2>
            <p className="text-xs leading-4 text-content-tertiary">
              Applied to every branch unless overridden
            </p>
          </div>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full min-w-[760px] border-separate border-spacing-0 text-left text-sm">
            <thead>
              <tr>
                <th scope="col" className={`${headCell} w-40`}>
                  Priority
                </th>
                <th scope="col" className={`${headCell} w-[200px]`}>
                  Acknowledge within
                </th>
                <th scope="col" className={`${headCell} w-[200px]`}>
                  Resolve within
                </th>
                <th scope="col" className={headCell}>
                  Warn at (% of target elapsed)
                </th>
              </tr>
            </thead>
            <tbody>
              {savedValues?.policies.map((row, index) => {
                const rowErrors = errors.policies?.[index]
                const name = `policies.${index}` as const
                return (
                  <tr key={row.priority}>
                    <th scope="row" className={`${bodyCell} font-normal`}>
                      <PriorityBadge priority={row.priority} />
                    </th>
                    <td className={bodyCell}>
                      <div className={`w-[164px] ${noWrap}`}>
                        <Input
                          aria-label={`${row.priority} acknowledge within`}
                          leadingIcon={<Clock size={18} className="shrink-0 text-content" aria-hidden />}
                          error={rowErrors?.acknowledge?.message}
                          {...register(`${name}.acknowledge`)}
                        />
                      </div>
                    </td>
                    <td className={bodyCell}>
                      <div className={`w-[164px] ${noWrap}`}>
                        <Input
                          aria-label={`${row.priority} resolve within`}
                          leadingIcon={<Clock size={18} className="shrink-0 text-content" aria-hidden />}
                          error={rowErrors?.resolve?.message}
                          {...register(`${name}.resolve`)}
                        />
                      </div>
                    </td>
                    <td className={bodyCell}>
                      <div className={`w-[150px] ${noWrap}`}>
                        <Input
                          aria-label={`${row.priority} warn at percent`}
                          inputMode="numeric"
                          error={rowErrors?.warnAt?.message}
                          {...register(`${name}.warnAt`)}
                        />
                      </div>
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>

        {!savedValues && !loadProblem && (
          <p className="px-5 py-10 text-center text-sm leading-5 text-content-secondary">Loading SLA policies…</p>
        )}

        <p className="flex items-center gap-1.5 px-5 py-3 text-xs leading-4 font-medium text-content-secondary">
          <Info size={14} className="shrink-0" aria-hidden />
          {savedNote && !isDirty ? savedNote : defaultNote}
        </p>
      </div>

      <div role="status" aria-live="polite">
        {toast && (
          <div className="fixed top-22 right-8 z-50 flex w-[360px] max-w-[calc(100vw-4rem)] items-center gap-3 rounded-lg bg-inverse px-4 py-3 shadow-[0_12px_24px_-4px_rgba(11,19,18,0.1),0_4px_8px_-4px_rgba(11,19,18,0.05)]">
            <CircleCheck size={18} className="shrink-0 text-green-500" aria-hidden />
            <p className="text-sm leading-5 font-medium text-content-inverse">{toast}</p>
          </div>
        )}
      </div>
    </form>
  )
}
