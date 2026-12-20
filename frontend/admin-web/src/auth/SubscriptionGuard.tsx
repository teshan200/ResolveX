import { useEffect, useState } from 'react'
import type { ReactNode } from 'react'
import { Link, Navigate } from 'react-router-dom'
import { AuthLayout } from '../layout/AuthLayout'
import type { Me } from '../services/meService'
import { fetchAccess } from '../services/subscriptionService'
import type { Access } from '../services/subscriptionService'
import { AccessContext } from './accessContext'
import { AuthMessage } from './AuthMessage'
import { useAuth } from './useAuth'

// Keeps a company whose trial or subscription has lapsed out of the product until it pays.
export function SubscriptionGuard({ me, children }: { me: Me; children: ReactNode }) {
  const { signOut } = useAuth()
  // undefined while loading; null when billing could not be asked, which must not lock anyone out.
  const [access, setAccess] = useState<Access | null | undefined>(undefined)
  const isAdmin = me.role === 'TENANT_ADMIN'

  useEffect(() => {
    let cancelled = false
    fetchAccess()
      .then((result) => !cancelled && setAccess(result))
      .catch(() => !cancelled && setAccess(null))
    return () => {
      cancelled = true
    }
  }, [])

  if (access === undefined) return <AuthMessage title="Loading…" busy />
  if (access?.level === 'NO_PLAN' && isAdmin) return <Navigate to="/choose-plan" replace />
  if (access?.level !== 'BLOCKED') return <AccessContext value={access}>{children}</AccessContext>

  const title =
    access.reason === 'TRIAL_EXPIRED' ? 'Your free trial has ended' : 'Your subscription is not active'

  return (
    <AuthLayout>
      <div className="flex flex-col gap-4">
        <h1 className="text-3xl leading-9.5 font-semibold tracking-[-0.3px]">{title}</h1>
        <p className="text-sm leading-5 text-content-secondary">
          {isAdmin
            ? 'Your data is safe. Subscribe to give your team access again.'
            : 'Please contact your company administrator. Your data is safe.'}
        </p>
        <div className="flex gap-4">
          {isAdmin && (
            <Link to="/choose-plan" className="font-semibold text-content-link hover:underline">
              Choose a plan
            </Link>
          )}
          <button
            type="button"
            className="cursor-pointer font-semibold text-content-link hover:underline"
            onClick={() => void signOut()}
          >
            Sign out
          </button>
        </div>
      </div>
    </AuthLayout>
  )
}
