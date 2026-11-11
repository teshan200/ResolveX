import { Link, Navigate } from 'react-router-dom'
import { AuthMessage } from '../auth/AuthMessage'
import { useAuth } from '../auth/useAuth'
import { AuthLayout } from '../layout/AuthLayout'
import { accessProblem, areaForRole } from '../services/meService'

// Asgardeo sends the browser back here after sign-in. The SDK exchanges the code for tokens, and AuthProvider
// asks the backend who the user is. The backend decides the role; the token is never trusted here.
export function AuthCallbackPage() {
  const auth = useAuth()

  switch (auth.status) {
    case 'loading':
      return <AuthMessage title="Signing you in…" message="This only takes a moment." busy />
    case 'signed-out':
      return (
        <AuthLayout>
          <div className="flex flex-col gap-3">
            <h1 className="text-3xl leading-9.5 font-semibold tracking-[-0.3px]">Sign-in did not finish</h1>
            <p className="text-sm leading-5 text-content-secondary">Please go back and try again.</p>
            <Link to="/login" className="font-semibold text-content-link hover:underline">
              Back to log in
            </Link>
          </div>
        </AuthLayout>
      )
    case 'error':
      return <AuthMessage title="We could not sign you in" message={auth.message} actions />
    case 'ready': {
      const problem = accessProblem(auth.me)
      if (problem) return <AuthMessage title={problem.title} message={problem.message} actions />
      return <Navigate to={areaForRole(auth.me.role) ?? '/login'} replace />
    }
  }
}
