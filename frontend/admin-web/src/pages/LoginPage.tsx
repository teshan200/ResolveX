import { Key, ShieldCheck } from 'lucide-react'
import { useState } from 'react'
import { Link, Navigate } from 'react-router-dom'
import { AuthMessage } from '../auth/AuthMessage'
import { startGoogleSignIn } from '../auth/nativeAuth'
import { useAuth } from '../auth/useAuth'
import { Button, GoogleButton } from '../components/ui'
import { LoginForm } from '../features/auth/LoginForm'
import { AuthLayout } from '../layout/AuthLayout'
import { accessProblem, areaForRole } from '../services/meService'

export function LoginPage() {
  const auth = useAuth()
  const [googleError, setGoogleError] = useState<string | null>(null)

  // Already signed in, or just signed in: carry on to the area for this user's role.
  if (auth.status === 'ready') {
    const problem = accessProblem(auth.me)
    if (problem) return <AuthMessage title={problem.title} message={problem.message} actions />
    return <Navigate to={areaForRole(auth.me.role) ?? '/login'} replace />
  }
  if (auth.status === 'error') {
    return <AuthMessage title="We could not sign you in" message={auth.message} actions />
  }

  const handleGoogle = () => {
    setGoogleError(null)
    startGoogleSignIn().catch(() => setGoogleError('We could not start Google sign-in. Please try again.'))
  }

  return (
    <AuthLayout>
      <div className="flex flex-col gap-2">
        <h1 className="text-3xl leading-9.5 font-semibold tracking-[-0.3px]">Welcome back</h1>
        <p className="text-sm leading-5 text-content-secondary">
          Log in to your restaurant operations workspace.
        </p>
      </div>

      <LoginForm />

      <div className="flex items-center gap-3 text-xs leading-4 font-medium text-content-tertiary">
        <span className="h-px flex-1 bg-line" />
        or
        <span className="h-px flex-1 bg-line" />
      </div>

      <GoogleButton onClick={handleGoogle} />

      {googleError && (
        <p
          role="alert"
          className="rounded-md border border-danger-border bg-danger-bg px-3 py-2 text-sm text-danger-fg"
        >
          {googleError}
        </p>
      )}

      <Button variant="outline" size="lg" className="w-full">
        <Key size={20} />
        Continue with SSO
      </Button>

      <p className="flex justify-center gap-1 text-[13px] leading-4.5 text-content-secondary">
        New to ResolveX?
        <Link to="/register" className="font-semibold text-content-link hover:underline">
          Create a company account
        </Link>
      </p>

      <p className="flex items-center gap-2 text-xs leading-4 text-content-tertiary">
        <ShieldCheck size={16} />
        Protected by rate limiting and encrypted sessions
      </p>
    </AuthLayout>
  )
}
