import { useAsgardeo } from '@asgardeo/react'
import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { AuthLayout } from '../layout/AuthLayout'
import { areaForRole, fetchMe } from '../services/meService'

type Outcome = { state: 'working' } | { state: 'stopped'; title: string; message: string }

// Asgardeo sends the browser back here after sign-in. The SDK exchanges the code for tokens, then we ask
// the backend who the user is (GET /me). The backend decides the role; the token is never trusted here.
export function AuthCallbackPage() {
  const { isSignedIn, isLoading, getAccessToken, signOut } = useAsgardeo()
  const navigate = useNavigate()
  const [outcome, setOutcome] = useState<Outcome>({ state: 'working' })

  useEffect(() => {
    if (isLoading || !isSignedIn) return
    let cancelled = false

    const stop = (title: string, message: string) => {
      if (!cancelled) setOutcome({ state: 'stopped', title, message })
    }

    getAccessToken()
      .then(fetchMe)
      .then((me) => {
        if (cancelled) return
        if (!me.registered) {
          return stop(
            'No workspace yet',
            'You signed in, but this account is not part of a company. Create a company account to continue.',
          )
        }
        if (!me.enabled) {
          return stop(
            'Workspace not active',
            'Your company is waiting for email verification, or the account has been suspended.',
          )
        }
        const area = areaForRole(me.role)
        if (!area) {
          return stop('Use the mobile app', 'Your role does not have access to the web dashboard.')
        }
        navigate(area, { replace: true })
      })
      .catch((error: Error) => stop('We could not sign you in', error.message))

    return () => {
      cancelled = true
    }
  }, [isLoading, isSignedIn, getAccessToken, navigate])

  // Signed out and finished loading: the sign-in did not complete.
  if (!isLoading && !isSignedIn) {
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
  }

  return (
    <AuthLayout>
      {outcome.state === 'working' ? (
        <div className="flex flex-col gap-3" role="status">
          <h1 className="text-3xl leading-9.5 font-semibold tracking-[-0.3px]">Signing you in…</h1>
          <p className="text-sm leading-5 text-content-secondary">This only takes a moment.</p>
        </div>
      ) : (
        <div className="flex flex-col gap-3">
          <h1 className="text-3xl leading-9.5 font-semibold tracking-[-0.3px]">{outcome.title}</h1>
          <p className="text-sm leading-5 text-content-secondary">{outcome.message}</p>
          <div className="flex gap-4">
            <Link to="/register" className="font-semibold text-content-link hover:underline">
              Create a company account
            </Link>
            <button
              type="button"
              className="cursor-pointer font-semibold text-content-link hover:underline"
              onClick={() => void signOut()}
            >
              Sign out
            </button>
          </div>
        </div>
      )}
    </AuthLayout>
  )
}
