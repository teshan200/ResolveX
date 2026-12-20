import type { ReactNode } from 'react'
import { Navigate } from 'react-router-dom'
import { accessProblem, areaForRole } from '../services/meService'
import { AuthMessage } from './AuthMessage'
import { useAuth } from './useAuth'

// Choosing and paying for a plan is for the signed-in administrator of an active company.
export function RequireCompanyAdmin({ children }: { children: ReactNode }) {
  const auth = useAuth()
  if (auth.status === 'loading') return <AuthMessage title="One moment…" message="Checking your sign-in." busy />
  if (auth.status === 'error') return <AuthMessage title="We could not sign you in" message={auth.message} actions />
  if (auth.status === 'signed-out') return <Navigate to="/login" replace />
  const problem = accessProblem(auth.me)
  if (problem) return <AuthMessage title={problem.title} message={problem.message} actions />
  if (auth.me.role !== 'TENANT_ADMIN') return <Navigate to={areaForRole(auth.me.role) ?? '/login'} replace />
  return children
}
