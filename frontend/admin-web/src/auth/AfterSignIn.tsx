import { useEffect, useState } from 'react'
import { Navigate } from 'react-router-dom'
import { areaForRole } from '../services/meService'
import type { Me } from '../services/meService'
import { fetchSubscription } from '../services/subscriptionService'
import { AuthMessage } from './AuthMessage'

// Where a person goes once signed in. A company that has not picked a plan yet does that first.
export function AfterSignIn({ me }: { me: Me }) {
  const home = areaForRole(me.role) ?? '/login'
  const [target, setTarget] = useState<string | null>(me.role === 'TENANT_ADMIN' ? null : home)

  useEffect(() => {
    if (me.role !== 'TENANT_ADMIN') return
    let cancelled = false
    fetchSubscription()
      .then((subscription) => {
        if (!cancelled) setTarget(subscription.status === 'NONE' ? '/choose-plan' : home)
      })
      // Billing being unreachable must not lock anyone out.
      .catch(() => {
        if (!cancelled) setTarget(home)
      })
    return () => {
      cancelled = true
    }
  }, [me.role, home])

  if (!target) return <AuthMessage title="Signing you in…" message="This only takes a moment." busy />
  return <Navigate to={target} replace />
}
