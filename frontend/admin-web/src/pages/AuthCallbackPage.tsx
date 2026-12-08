import { useEffect, useRef, useState } from 'react'
import { Link, Navigate, useLocation } from 'react-router-dom'
import { AuthMessage } from '../auth/AuthMessage'
import { useAuth } from '../auth/useAuth'
import { AuthLayout } from '../layout/AuthLayout'
import { accessProblem, areaForRole } from '../services/meService'

function Stopped({ title, message }: { title: string; message: string }) {
  return (
    <AuthLayout>
      <div className="flex flex-col gap-3">
        <h1 className="text-3xl leading-9.5 font-semibold tracking-[-0.3px]">{title}</h1>
        <p className="text-sm leading-5 text-content-secondary">{message}</p>
        <Link to="/login" className="font-semibold text-content-link hover:underline">
          Back to log in
        </Link>
      </div>
    </AuthLayout>
  )
}

// Google sends the browser back here with ?code=…&state=…. We swap the code for tokens, then the backend
// (GET /me) says who the user is and which area they belong to. The token is never trusted for the role.
export function AuthCallbackPage() {
  const auth = useAuth()
  const { completeGoogleSignIn } = auth
  const { search } = useLocation()
  const [callbackError, setCallbackError] = useState<string | null>(null)
  const started = useRef(false)

  const params = new URLSearchParams(search)
  const returningFromGoogle = params.has('code') || params.has('error')

  useEffect(() => {
    // A code can be swapped only once, so guard against React running this effect twice in development.
    if (!returningFromGoogle || started.current) return
    started.current = true
    completeGoogleSignIn(search).catch((error: Error) => setCallbackError(error.message))
  }, [returningFromGoogle, completeGoogleSignIn, search])

  if (callbackError) return <Stopped title="We could not sign you in" message={callbackError} />

  switch (auth.status) {
    case 'loading':
      return <AuthMessage title="Signing you in…" message="This only takes a moment." busy />
    case 'signed-out':
      return returningFromGoogle ? (
        <AuthMessage title="Signing you in…" message="This only takes a moment." busy />
      ) : (
        <Stopped title="Sign-in did not finish" message="Please go back and try again." />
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
