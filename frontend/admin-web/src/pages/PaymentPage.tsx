import { useEffect, useState } from 'react'
import { Navigate, useLocation, useNavigate } from 'react-router-dom'
import { OrderSummary } from '../features/payment/OrderSummary'
import { PaymentForm } from '../features/payment/PaymentForm'
import { OnboardingLayout } from '../layout/OnboardingLayout'
import { getPlan } from '../services/planService'
import { fetchSubscription } from '../services/subscriptionService'
import type { CouponQuote } from '../services/subscriptionService'
import type { PlanId } from '../types/plan'

interface PaymentState {
  planId: PlanId
  outlets: number
}

export function PaymentPage() {
  const navigate = useNavigate()
  const state = useLocation().state as PaymentState | null
  const [trialAvailable, setTrialAvailable] = useState(false)
  const [quote, setQuote] = useState<CouponQuote | null>(null)

  useEffect(() => {
    fetchSubscription()
      .then((subscription) => setTrialAvailable(subscription.status === 'NONE'))
      .catch(() => setTrialAvailable(false))
  }, [])

  if (!state) return <Navigate to="/choose-plan" replace />

  const plan = getPlan(state.planId)

  return (
    <OnboardingLayout step={3}>
      <div className="mx-auto flex max-w-131.25 flex-col items-center gap-2 text-center">
        <h1 className="text-3xl leading-9.5 font-semibold tracking-[-0.3px]">
          Complete your setup
        </h1>
        <p className="text-base leading-6 text-content-secondary">
          {trialAvailable
            ? `Try ${plan.name} free for 14 days, or subscribe now.`
            : `Subscribe to the ${plan.name} plan.`}
        </p>
      </div>

      <div className="mx-auto grid w-full max-w-266 items-start gap-6 lg:grid-cols-[620px_420px]">
        <PaymentForm
          planId={state.planId}
          outlets={state.outlets}
          trialAvailable={trialAvailable}
          quote={quote}
          onQuote={setQuote}
          onBack={() => navigate('/choose-plan')}
          onTrialStarted={() => navigate('/onboarding-success')}
        />
        <OrderSummary plan={plan} outlets={state.outlets} trialAvailable={trialAvailable} quote={quote} />
      </div>
    </OnboardingLayout>
  )
}
