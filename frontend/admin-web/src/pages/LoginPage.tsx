import { useAsgardeo } from '@asgardeo/react'
import { ArrowRight, ShieldCheck } from 'lucide-react'
import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { Button, GoogleButton } from '../components/ui'
import { AuthLayout } from '../layout/AuthLayout'

export function LoginPage() {
  const navigate = useNavigate()
  const { signIn, isLoading } = useAsgardeo()
  const [error, setError] = useState<string | null>(null)

  // Sign-in happens on Asgardeo's own page, so the password never passes through this app.
  const handleSignIn = async () => {
    setError(null)
    try {
      await signIn()
    } catch {
      setError('We could not start sign-in. Please try again.')
    }
  }

  return (
    <AuthLayout>
      <div className="flex flex-col gap-2">
        <h1 className="text-3xl leading-9.5 font-semibold tracking-[-0.3px]">Welcome back</h1>
        <p className="text-sm leading-5 text-content-secondary">
          Log in to your restaurant operations workspace.
        </p>
      </div>

      <Button size="lg" className="w-full" loading={isLoading} onClick={handleSignIn}>
        Log in with Asgardeo
        <ArrowRight size={20} />
      </Button>

      {error && (
        <p className="rounded-md border border-danger-border bg-danger-bg px-3 py-2 text-sm text-danger-fg">
          {error}
        </p>
      )}

      <div className="flex items-center gap-3 text-xs leading-4 font-medium text-content-tertiary">
        <span className="h-px flex-1 bg-line" />
        or
        <span className="h-px flex-1 bg-line" />
      </div>

      <GoogleButton onClick={() => navigate('/signin/google')} />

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
