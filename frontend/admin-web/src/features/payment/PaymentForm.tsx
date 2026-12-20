import { zodResolver } from '@hookform/resolvers/zod'
import { ArrowLeft, CreditCard, ShieldCheck, TriangleAlert } from 'lucide-react'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Button, Input } from '../../components/ui'
import { payWithPayHere, startTrial } from '../../services/subscriptionService'
import type { PlanId } from '../../types/plan'
import { billingSchema } from './schema'
import type { BillingFormValues } from './schema'

interface PaymentFormProps {
  planId: PlanId
  outlets: number
  // False once the company has already started a plan.
  trialAvailable: boolean
  onBack: () => void
  onTrialStarted: () => void
}

export function PaymentForm({ planId, outlets, trialAvailable, onBack, onTrialStarted }: PaymentFormProps) {
  const [serverError, setServerError] = useState<string | null>(null)
  const [startingTrial, setStartingTrial] = useState(false)

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<BillingFormValues>({
    resolver: zodResolver(billingSchema),
    defaultValues: { address: '', city: '' },
  })

  const fail = (error: unknown) => setServerError(error instanceof Error ? error.message : 'Something went wrong')

  const beginTrial = async () => {
    setServerError(null)
    setStartingTrial(true)
    try {
      await startTrial(planId, outlets)
      onTrialStarted()
    } catch (error) {
      fail(error)
      setStartingTrial(false)
    }
  }

  const pay = async (values: BillingFormValues) => {
    setServerError(null)
    try {
      await payWithPayHere({ planId, outlets, ...values })
    } catch (error) {
      fail(error)
    }
  }

  return (
    <div className="flex flex-col gap-5 rounded-2xl border border-line bg-surface p-8">
      {trialAvailable && (
        <>
          <h2 className="text-lg leading-6.5 font-semibold">Start free</h2>
          <p className="text-[13px] leading-4.5 text-content-secondary">
            14 days with everything included. No card needed.
          </p>
          <Button size="lg" className="w-full" loading={startingTrial} onClick={beginTrial}>
            Start 14-day free trial
          </Button>
          <div className="h-px bg-line" />
        </>
      )}

      <form onSubmit={handleSubmit(pay)} noValidate className="flex flex-col gap-5">
        <h2 className="text-lg leading-6.5 font-semibold">Pay monthly with PayHere</h2>
        <div className="flex gap-3 rounded-lg border border-warning-border bg-warning-bg px-4 py-3">
          <TriangleAlert size={20} className="mt-0.5 shrink-0 text-warning-fg" />
          <p className="text-[13px] leading-4.5 text-content-secondary">
            Test gateway: no real charges. You enter your card on PayHere’s page.
          </p>
        </div>
        <Input label="Billing address" error={errors.address?.message} {...register('address')} />
        <Input label="City" error={errors.city?.message} {...register('city')} />
        <p className="flex items-center gap-2 text-xs leading-4 text-content-tertiary">
          <ShieldCheck size={14} />
          ResolveX never sees your card details
        </p>
        <Button type="submit" variant="outline" size="lg" className="w-full" loading={isSubmitting}>
          <CreditCard size={20} />
          Subscribe now with PayHere
        </Button>
      </form>

      {serverError && (
        <p role="alert" className="rounded-md border border-danger-border bg-danger-bg px-3 py-2 text-sm text-danger-fg">
          {serverError}
        </p>
      )}

      <button
        type="button"
        onClick={onBack}
        className="flex w-fit cursor-pointer items-center gap-1.5 text-[13px] leading-4.5 font-semibold text-content-link hover:underline"
      >
        <ArrowLeft size={16} />
        Back to plans
      </button>
    </div>
  )
}
