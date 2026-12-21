import { Activity, CircleAlert, CircleCheck, CircleDot, CreditCard, Download, Layers, Mail, Pencil, RotateCw } from 'lucide-react'
import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { AlertBanner, Button, IconButton, StatusPill, Tag } from '../components/ui'
import { cn } from '../components/ui/cn'
import { downloadCsv, exportFilename, reportToCsv } from '../features/export/csv'
import { listBranches } from '../services/orgService'
import { formatLkr, getPlan } from '../services/planService'
import { cancelSubscription, fetchPayments, fetchSubscription } from '../services/subscriptionService'
import type { Payment, Subscription } from '../services/subscriptionService'

interface Invoice {
  id: string
  date: string
  amount: string
  status: 'Upcoming' | 'Paid' | 'Failed'
}

const statusLabels: Record<Subscription['status'], string> = {
  NONE: 'No plan',
  TRIALING: 'Free trial',
  TRIAL_EXPIRED: 'Trial ended',
  ACTIVE: 'Active',
  PAST_DUE: 'Past due · grace period',
  CANCELLED: 'Cancelled',
}

function day(value: string | null) {
  return value
    ? new Date(value).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' })
    : '—'
}

function Row({ label, value, danger = false }: { label: string; value: string; danger?: boolean }) {
  return (
    <div className="flex text-[13px] leading-4.5">
      <p className="flex-1 text-content-secondary">{label}</p>
      <p className={cn('font-semibold whitespace-nowrap', danger && 'text-danger-fg')}>{value}</p>
    </div>
  )
}

const head =
  'flex h-10 items-center gap-1 border-b border-line bg-canvas px-4 text-xs leading-4 font-semibold whitespace-nowrap text-content-secondary'
const cell = 'flex h-14 items-center gap-2 overflow-hidden px-4'

function CardHeader({ icon: Icon, title, children }: { icon?: typeof Layers; title: string; children?: React.ReactNode }) {
  return (
    <div className="flex items-center gap-3 border-b border-line-subtle px-5 py-4">
      {Icon && <Icon size={18} className="shrink-0 text-content-brand" aria-hidden />}
      <h2 className="min-w-0 flex-1 text-base leading-6 font-semibold whitespace-nowrap">{title}</h2>
      {children}
    </div>
  )
}

function InvoiceStatus({ status }: { status: Invoice['status'] }) {
  if (status === 'Upcoming')
    return (
      <StatusPill tone="new" icon={CircleDot}>
        Upcoming
      </StatusPill>
    )
  if (status === 'Failed')
    return (
      <span className="inline-flex h-5 items-center gap-1 rounded-full px-2 text-xs leading-4 font-semibold text-danger-fg">
        <CircleAlert size={12} aria-hidden />
        Failed
      </span>
    )
  return (
    <StatusPill tone="resolved" icon={CircleCheck}>
      Paid
    </StatusPill>
  )
}

/** Tenant admin "Billing & plan" tab (Figma nodes 46:10121 and 46:10597). The card itself is kept by PayHere. */
export function BillingPage() {
  const navigate = useNavigate()
  const [subscription, setSubscription] = useState<Subscription | null>(null)
  const [payments, setPayments] = useState<Payment[]>([])
  // null when org-service cannot be asked: the plan's allowance is still shown.
  const [outletsUsed, setOutletsUsed] = useState<number | null>(null)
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
    listBranches()
      .then((branches) => setOutletsUsed(branches.total))
      .catch(() => setOutletsUsed(null))
  }, [])

  if (!subscription) {
    return <p className="text-sm text-content-secondary">{error ?? 'Loading…'}</p>
  }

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

  const plan = subscription.planId ? getPlan(subscription.planId) : null
  const outlets = subscription.outlets ?? 0
  const extra = plan ? Math.max(0, outlets - plan.includedOutlets) : 0
  const price = subscription.amount === null ? '—' : formatLkr(subscription.amount)
  const active = subscription.status === 'ACTIVE'
  const failed = subscription.status === 'PAST_DUE'
  const card = payments.find((payment) => payment.status === 'PAID' && payment.cardLast4)
  const used = outletsUsed === null || outlets === 0 ? 0 : Math.min(100, Math.round((outletsUsed / outlets) * 100))
  const choosePlan = () => navigate('/choose-plan')
  // PayHere cannot change a running subscription; it is cancelled and a new one started.
  const changeHint = active ? 'Cancel the subscription first to change plan' : undefined

  const invoices: Invoice[] = [
    ...(active ? [{ id: 'Next payment', date: day(subscription.paidUntil), amount: price, status: 'Upcoming' as const }] : []),
    ...payments.map((payment) => ({
      id: payment.id,
      date: day(payment.date),
      amount: formatLkr(payment.amount),
      status: payment.status === 'PAID' ? ('Paid' as const) : ('Failed' as const),
    })),
  ]

  const downloadInvoice = (i: Invoice) =>
    downloadCsv(
      exportFilename(`invoice-${i.id}`),
      reportToCsv({
        title: `Invoice ${i.id}`,
        meta: [['Company', subscription.companyName]],
        sections: [{ title: 'Invoice', columns: ['Invoice', 'Date', 'Amount', 'Status'], rows: [[i.id, i.date, i.amount, i.status]] }],
      }),
    )

  return (
    <div className="flex flex-col gap-6">
      <header className="flex items-center gap-4">
        <div className="flex min-w-0 flex-1 flex-col gap-1">
          <h1 className="text-2xl leading-8 font-semibold tracking-[-0.12px]">Billing &amp; plan</h1>
          <p className="text-sm leading-5 text-content-secondary">Manage your subscription, usage and invoices.</p>
        </div>
        <Button variant="outline" className="font-semibold!" onClick={() => navigate('/#pricing')}>
          <Layers size={18} aria-hidden />
          Compare plans
        </Button>
      </header>

      {error && (
        <p role="alert" className="rounded-md border border-danger-border bg-danger-bg px-3 py-2 text-sm text-danger-fg">
          {error}
        </p>
      )}

      {failed && (
        <AlertBanner
          title="Payment failed — your grace period is running"
          description="We couldn’t take your last payment. Subscribe again before access stops to keep SLA alerts and escalations running."
          action="Pay now"
          onAction={choosePlan}
        />
      )}

      <div className="flex items-start gap-6">
        <section aria-label="Current plan" className="flex min-w-0 flex-1 flex-col overflow-hidden rounded-xl border border-line bg-surface">
          <CardHeader icon={Layers} title="Current plan">
            {failed ? (
              <span className="inline-flex h-5 items-center gap-1 rounded-full bg-danger-bg px-2 text-xs leading-4 font-semibold whitespace-nowrap text-danger-fg">
                <CircleAlert size={12} aria-hidden />
                Past due · grace period
              </span>
            ) : (
              <StatusPill tone={active ? 'resolved' : 'new'} icon={active ? CircleCheck : CircleDot}>
                {statusLabels[subscription.status]}
              </StatusPill>
            )}
          </CardHeader>
          <div className="flex flex-col gap-4 p-5">
            <div className="flex items-baseline gap-2 whitespace-nowrap">
              <p className="text-[30px] leading-[38px] font-semibold tracking-[-0.3px]">{plan?.name ?? 'No plan'}</p>
              {plan && (
                <p className="text-sm leading-5 text-content-secondary">
                  {price} · {extra > 0 ? `${plan.includedOutlets} outlets included + ${extra} additional` : `${outlets} outlets`}
                </p>
              )}
            </div>
            {subscription.status === 'CANCELLED' ? (
              <Row label="Access until" value={day(subscription.paidUntil)} />
            ) : (
              <Row
                label="Next invoice"
                danger={failed}
                value={active ? `${price} on ${day(subscription.paidUntil)}` : failed ? `${price} · overdue` : '—'}
              />
            )}
            {subscription.trialEndsAt && (
              <Row
                label="Trial"
                value={`${subscription.status === 'TRIALING' ? 'Ends' : 'Ended'} ${day(subscription.trialEndsAt)}`}
              />
            )}
            {confirming ? (
              <div className="flex flex-col gap-3 rounded-lg border border-danger-border bg-danger-bg p-4">
                <p className="text-sm leading-5">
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
              <div className="flex gap-2">
                {failed ? (
                  <Button className="font-semibold!" onClick={choosePlan}>
                    <RotateCw size={18} aria-hidden />
                    Retry payment
                  </Button>
                ) : (
                  <Button className="font-semibold!" disabled={active} title={changeHint} onClick={choosePlan}>
                    <Layers size={18} aria-hidden />
                    {active || plan ? 'Change plan' : 'Choose a plan'}
                  </Button>
                )}
                <Button
                  variant="ghost"
                  className="font-semibold! text-content-secondary!"
                  disabled={active || !plan}
                  title={changeHint}
                  onClick={choosePlan}
                >
                  Downgrade
                </Button>
                <Button
                  variant="ghost"
                  className="font-semibold! text-content-secondary!"
                  disabled={!subscription.cancellable}
                  onClick={() => setConfirming(true)}
                >
                  Cancel subscription
                </Button>
              </div>
            )}
          </div>
        </section>

        <section aria-label="Usage this cycle" className="flex min-w-0 flex-1 flex-col overflow-hidden rounded-xl border border-line bg-surface">
          <CardHeader icon={Activity} title="Usage this cycle" />
          <div className="flex flex-col gap-4 p-5">
            <div className="flex flex-col gap-1.5">
              <div className="flex justify-between text-[13px] leading-4.5 whitespace-nowrap">
                <p className="font-medium">Outlets</p>
                <p className="text-content-secondary">
                  {outletsUsed === null ? `${outlets} in your plan` : `${outletsUsed} of ${outlets}`}
                </p>
              </div>
              <div
                role="progressbar"
                aria-label="Outlets used"
                aria-valuemin={0}
                aria-valuemax={100}
                aria-valuenow={used}
                className="h-2 overflow-hidden rounded-full bg-muted"
              >
                <div className="h-full rounded-full bg-brand" style={{ width: `${used}%` }} />
              </div>
            </div>
          </div>
        </section>
      </div>

      <div className="flex items-start gap-6">
        <section
          aria-label="Payment method"
          className={cn(
            'flex w-[380px] shrink-0 flex-col overflow-hidden rounded-xl border bg-surface',
            failed ? 'border-danger-solid' : 'border-line',
          )}
        >
          <CardHeader icon={CreditCard} title="Payment method" />
          <div className="flex flex-col gap-4 p-5">
            <div className={cn('flex items-center gap-3 rounded-lg p-4', failed ? 'bg-danger-bg' : 'bg-canvas')}>
              {card ? (
                <>
                  <span className="flex h-[30px] w-11 shrink-0 items-center justify-center rounded-sm bg-inverse text-xs leading-4 font-semibold text-content-inverse">
                    {card.cardMethod}
                  </span>
                  <div className="min-w-0 flex-1 whitespace-nowrap">
                    <p className="text-sm leading-5 font-semibold">•••• {card.cardLast4}</p>
                    {card.cardExpiry && (
                      <p className="text-xs leading-4 text-content-tertiary">Expires {card.cardExpiry}</p>
                    )}
                  </div>
                </>
              ) : (
                <p className="text-sm leading-5 text-content-secondary">
                  {payments.length > 0 ? 'Your card is saved securely at PayHere.' : 'No card yet.'}
                </p>
              )}
            </div>
            <div className="flex">
              <Tag tone="info">Sandbox gateway · test mode</Tag>
            </div>
            <Button
              variant="outline"
              className="w-full font-semibold!"
              disabled={active}
              title={active ? 'To use another card, cancel and subscribe again' : undefined}
              onClick={choosePlan}
            >
              <Pencil size={18} aria-hidden />
              Update card
            </Button>
          </div>
        </section>

        <section aria-label="Invoices" className="flex min-w-0 flex-1 flex-col overflow-hidden rounded-xl border border-line bg-surface">
          <CardHeader title="Invoices">
            <Button
              variant="ghost"
              size="sm"
              className="text-content-secondary!"
              title={`Receipts go to ${subscription.email}`}
            >
              <Mail size={16} aria-hidden />
              Billing email
            </Button>
          </CardHeader>
          <div role="table" aria-label="Invoices">
            <div role="row" className="flex w-full">
              <div role="columnheader" className={cn(head, 'w-[170px] shrink-0')}>Invoice</div>
              <div role="columnheader" className={cn(head, 'w-[150px] shrink-0')}>Date</div>
              <div role="columnheader" className={cn(head, 'min-w-0 flex-1')}>Amount</div>
              <div role="columnheader" className={cn(head, 'w-[130px] shrink-0')}>Status</div>
              <div role="columnheader" className={cn(head, 'w-14 shrink-0')} />
            </div>
            {invoices.length === 0 && (
              <p className="px-4 py-4 text-sm text-content-secondary">No payments yet.</p>
            )}
            {invoices.map((i) => (
              <div
                key={i.id}
                role="row"
                className={cn(
                  'flex w-full border-b border-line-subtle last:border-b-0',
                  i.status === 'Failed' ? 'bg-danger-bg' : 'bg-surface',
                )}
              >
                <div className={cn(cell, 'w-[170px] shrink-0')}>
                  <p className="min-w-0 flex-1 truncate font-mono text-xs leading-4 font-medium">{i.id}</p>
                </div>
                <div className={cn(cell, 'w-[150px] shrink-0')}>
                  <p className="min-w-0 flex-1 truncate text-[13px] leading-4.5 text-content-secondary">{i.date}</p>
                </div>
                <div className={cn(cell, 'min-w-0 flex-1')}>
                  <p className="min-w-0 flex-1 truncate text-sm leading-5">{i.amount}</p>
                </div>
                <div className={cn(cell, 'w-[130px] shrink-0')}>
                  <InvoiceStatus status={i.status} />
                </div>
                <div className={cn(cell, 'w-14 shrink-0')}>
                  <IconButton icon={Download} label={`Download ${i.id}`} size="sm" onClick={() => downloadInvoice(i)} />
                </div>
              </div>
            ))}
          </div>
        </section>
      </div>
    </div>
  )
}
