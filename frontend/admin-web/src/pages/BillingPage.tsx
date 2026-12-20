import { CircleAlert, CircleCheck, CircleDot, Download, Layers } from 'lucide-react'
import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { Button, IconButton, StatusPill } from '../components/ui'
import { downloadCsv, exportFilename, reportToCsv } from '../features/export/csv'
import { formatLkr, getPlan } from '../services/planService'
import { cancelSubscription, fetchPayments, fetchSubscription } from '../services/subscriptionService'
import type { Payment, Subscription } from '../services/subscriptionService'

function day(value: string | null) {
  return value
    ? new Date(value).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' })
    : '—'
}

const statusLabels: Record<Subscription['status'], string> = {
  NONE: 'No plan',
  TRIALING: 'Free trial',
  TRIAL_EXPIRED: 'Trial ended',
  ACTIVE: 'Active',
  PAST_DUE: 'Payment failed',
  CANCELLED: 'Cancelled',
}

function Row({ label, value }: { label: string; value: string }) {
  return (
    <div className="flex text-[13px] leading-4.5">
      <p className="flex-1 text-content-secondary">{label}</p>
      <p className="font-semibold">{value}</p>
    </div>
  )
}

/** Tenant admin "Billing & plan". Card details live only at PayHere, so none are shown here. */
export function BillingPage() {
  const [subscription, setSubscription] = useState<Subscription | null>(null)
  const [payments, setPayments] = useState<Payment[]>([])
  const [error, setError] = useState<string | null>(null)
  const [confirming, setConfirming] = useState(false)
  const [cancelling, setCancelling] = useState(false)

  const fail = (reason: unknown) => setError(reason instanceof Error ? reason.message : 'Something went wrong')

  useEffect(() => {
    Promise.all([fetchSubscription(), fetchPayments()])
      .then(([current, history]) => {
        setSubscription(current)
        setPayments(history)
      })
      .catch(fail)
  }, [])

  const cancel = async () => {
    setError(null)
    setCancelling(true)
    try {
      setSubscription(await cancelSubscription())
      setConfirming(false)
    } catch (reason) {
      fail(reason)
    }
    setCancelling(false)
  }

  const download = (payment: Payment) =>
    downloadCsv(
      exportFilename(`payment-${payment.id}`),
      reportToCsv({
        title: `Payment ${payment.id}`,
        meta: [['Company', subscription?.companyName ?? '']],
        sections: [
          {
            title: 'Payment',
            columns: ['Payment', 'Date', 'Amount', 'Status'],
            rows: [[payment.id, day(payment.date), formatLkr(payment.amount), payment.status]],
          },
        ],
      }),
    )

  const active = subscription?.status === 'ACTIVE'
  const plan = subscription?.planId ? getPlan(subscription.planId) : null

  return (
    <div className="flex flex-col gap-6">
      <header className="flex flex-col gap-1">
        <h1 className="text-2xl leading-8 font-semibold tracking-[-0.12px]">Billing &amp; plan</h1>
        <p className="text-sm leading-5 text-content-secondary">Your subscription and payments.</p>
      </header>

      {error && (
        <p role="alert" className="rounded-md border border-danger-border bg-danger-bg px-3 py-2 text-sm text-danger-fg">
          {error}
        </p>
      )}

      {subscription && (
        <section aria-label="Current plan" className="flex flex-col gap-4 rounded-xl border border-line bg-surface p-5">
          <div className="flex items-center gap-3">
            <Layers size={18} className="text-content-brand" aria-hidden />
            <h2 className="flex-1 text-base leading-6 font-semibold">Current plan</h2>
            <StatusPill tone={active ? 'resolved' : 'new'} icon={active ? CircleCheck : CircleDot}>
              {statusLabels[subscription.status]}
            </StatusPill>
          </div>

          {plan && subscription.amount !== null && (
            <div className="flex items-baseline gap-2">
              <p className="text-[30px] leading-[38px] font-semibold tracking-[-0.3px]">{plan.name}</p>
              <p className="text-sm leading-5 text-content-secondary">
                {formatLkr(subscription.amount)} a month · {subscription.outlets} outlets
              </p>
            </div>
          )}

          {subscription.status === 'TRIALING' && <Row label="Trial ends" value={day(subscription.trialEndsAt)} />}
          {active && <Row label="Next payment" value={day(subscription.paidUntil)} />}
          {subscription.status === 'CANCELLED' && (
            <Row label="Access until" value={day(subscription.paidUntil)} />
          )}

          {confirming ? (
            <div className="flex flex-col gap-3 rounded-lg border border-danger-border bg-danger-bg p-4">
              <p className="flex items-center gap-2 text-sm leading-5">
                <CircleAlert size={16} className="shrink-0 text-danger-fg" aria-hidden />
                No more charges will be made. You keep access until the month you paid for ends.
              </p>
              <div className="flex gap-2">
                <Button loading={cancelling} onClick={cancel}>
                  Yes, cancel subscription
                </Button>
                <Button variant="outline" onClick={() => setConfirming(false)}>
                  Keep it
                </Button>
              </div>
            </div>
          ) : (
            <div className="flex gap-4">
              {!active && (
                <Link to="/choose-plan">
                  <Button className="font-semibold!">Choose a plan</Button>
                </Link>
              )}
              {subscription.cancellable && (
                <Button variant="ghost" className="font-semibold! text-content-secondary!" onClick={() => setConfirming(true)}>
                  Cancel subscription
                </Button>
              )}
            </div>
          )}
        </section>
      )}

      <section aria-label="Payments" className="overflow-hidden rounded-xl border border-line bg-surface">
        <h2 className="border-b border-line-subtle px-5 py-4 text-base leading-6 font-semibold">Payments</h2>
        {payments.length === 0 ? (
          <p className="px-5 py-4 text-sm text-content-secondary">No payments yet.</p>
        ) : (
          <table className="w-full text-left text-sm leading-5">
            <thead className="bg-canvas text-xs text-content-secondary">
              <tr>
                <th className="px-4 py-3">PayHere payment</th>
                <th className="px-4 py-3">Date</th>
                <th className="px-4 py-3">Amount</th>
                <th className="px-4 py-3">Status</th>
                <th className="w-14" />
              </tr>
            </thead>
            <tbody>
              {payments.map((payment) => (
                <tr key={`${payment.id}-${payment.status}`} className="border-t border-line-subtle">
                  <td className="px-4 py-3 font-mono text-xs">{payment.id}</td>
                  <td className="px-4 py-3">{day(payment.date)}</td>
                  <td className="px-4 py-3">{formatLkr(payment.amount)}</td>
                  <td className="px-4 py-3">{payment.status === 'PAID' ? 'Paid' : 'Failed'}</td>
                  <td className="px-2">
                    <IconButton icon={Download} label={`Download ${payment.id}`} size="sm" onClick={() => download(payment)} />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>
    </div>
  )
}
