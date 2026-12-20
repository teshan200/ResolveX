import { Navigate } from 'react-router-dom'
import type { ReactNode } from 'react'
import { accessProblem, areaForRole } from '../services/meService'
import { AuthMessage } from './AuthMessage'
import { SubscriptionGuard } from './SubscriptionGuard'
import { useAuth } from './useAuth'

// Teammates can switch the guards off while building screens: set VITE_DISABLE_ROUTE_GUARDS=true in a local
// .env. It only works in the dev server. This only hides pages: the backend checks every request anyway.
const guardsOff = import.meta.env.DEV && import.meta.env.VITE_DISABLE_ROUTE_GUARDS === 'true'

// Lets a user into an area only when the backend says their role belongs there.
export function RequireArea({ basePath, children }: { basePath: string; children: ReactNode }) {
  const auth = useAuth()

  if (guardsOff) return children

  switch (auth.status) {
    case 'loading':
      return <AuthMessage title="Loading…" busy />
    case 'signed-out':
      return <Navigate to="/login" replace />
    case 'error':
      return <AuthMessage title="We could not check your account" message={auth.message} actions />
    case 'ready': {
      const problem = accessProblem(auth.me)
      if (problem) return <AuthMessage title={problem.title} message={problem.message} actions />
      const ownArea = areaForRole(auth.me.role)
      // Signed in, but this area belongs to another role: send them to their own.
      if (ownArea !== basePath) return <Navigate to={ownArea ?? '/login'} replace />
      // The platform's own administrators have no subscription.
      if (auth.me.role === 'SUPER_ADMIN') return children
      return <SubscriptionGuard me={auth.me}>{children}</SubscriptionGuard>
    }
  }
}
