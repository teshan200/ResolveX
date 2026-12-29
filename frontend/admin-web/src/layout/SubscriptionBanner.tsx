import { TriangleAlert } from 'lucide-react'
import { useContext, useState } from 'react'
import { Link } from 'react-router-dom'
import { AccessContext } from '../auth/accessContext'
import { useAuth } from '../auth/useAuth'

const NOTICE_DAYS = 3

// Warns before access stops: the last days of a trial, and the grace period after a failed payment.
export function SubscriptionBanner() {
  const access = useContext(AccessContext)
  const auth = useAuth()
  const [now] = useState(() => Date.now())

  if (!access?.endsAt || auth.status !== 'ready') return null
  const end = new Date(access.endsAt)
  const trialEnding =
    access.reason === 'TRIALING' && end.getTime() - now <= NOTICE_DAYS * 24 * 60 * 60 * 1000
  if (!trialEnding && access.level !== 'GRACE') return null

  const date = end.toLocaleDateString('en-GB', { day: 'numeric', month: 'long' })

  return (
    <div
      role="status"
      className="flex items-center gap-3 border-b border-warning-border bg-warning-bg px-8 py-3 text-sm text-content-secondary"
    >
      <TriangleAlert size={18} className="shrink-0 text-warning-fg" />
      <span>
        {trialEnding
          ? `Your free trial ends on ${date}.`
          : `Your last payment failed. Access stops on ${date}.`}
      </span>
      {auth.me.role === 'TENANT_ADMIN' && (
        <Link to="/choose-plan" className="font-semibold text-content-link hover:underline">
          Subscribe now
        </Link>
      )}
    </div>
  )
}
