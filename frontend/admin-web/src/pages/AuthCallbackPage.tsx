import { useAsgardeo } from '@asgardeo/react'
import { Link, Navigate } from 'react-router-dom'
import { AuthLayout } from '../layout/AuthLayout'

// Asgardeo sends the browser back here after sign-in. The SDK exchanges the code for tokens;
// once that is done the user continues. Which area opens is decided in a later step, from the backend.
export function AuthCallbackPage() {
  const { isSignedIn, isLoading } = useAsgardeo()

  if (isSignedIn) return <Navigate to="/super-admin" replace />

  return (
    <AuthLayout>
      {isLoading ? (
        <div className="flex flex-col gap-3" role="status">
          <h1 className="text-3xl leading-9.5 font-semibold tracking-[-0.3px]">Signing you in…</h1>
          <p className="text-sm leading-5 text-content-secondary">This only takes a moment.</p>
        </div>
      ) : (
        <div className="flex flex-col gap-3">
          <h1 className="text-3xl leading-9.5 font-semibold tracking-[-0.3px]">Sign-in did not finish</h1>
          <p className="text-sm leading-5 text-content-secondary">
            Please go back and try again.
          </p>
          <Link to="/login" className="font-semibold text-content-link hover:underline">
            Back to log in
          </Link>
        </div>
      )}
    </AuthLayout>
  )
}
