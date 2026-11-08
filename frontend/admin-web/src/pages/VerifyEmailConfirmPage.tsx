import { ArrowRight, CircleAlert, CircleCheck } from 'lucide-react'
import { useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { Button, Input, Stepper } from '../components/ui'
import { AuthLayout } from '../layout/AuthLayout'
import { resendVerificationEmail, verifyEmail } from '../services/registrationService'

type Outcome = { state: 'verifying' } | { state: 'verified' } | { state: 'failed'; message: string }

// The page behind the link in the verification email: /verify-email/confirm?token=...
export function VerifyEmailConfirmPage() {
  const [searchParams] = useSearchParams()
  const token = searchParams.get('token')

  const [outcome, setOutcome] = useState<Outcome>(
    token ? { state: 'verifying' } : { state: 'failed', message: 'This verification link is incomplete.' },
  )

  useEffect(() => {
    if (!token) return
    let cancelled = false
    verifyEmail(token)
      .then(() => {
        if (!cancelled) setOutcome({ state: 'verified' })
      })
      .catch((error: Error) => {
        if (!cancelled) setOutcome({ state: 'failed', message: error.message })
      })
    return () => {
      cancelled = true
    }
  }, [token])

  return (
    <AuthLayout>
      <Stepper steps={['Account', 'Plan', 'Payment']} current={1} />

      {outcome.state === 'verifying' && (
        <div className="flex flex-col gap-3" role="status">
          <h1 className="text-3xl leading-9.5 font-semibold tracking-[-0.3px]">Verifying your email…</h1>
          <p className="text-sm leading-5 text-content-secondary">This only takes a moment.</p>
        </div>
      )}

      {outcome.state === 'verified' && (
        <>
          <div className="flex flex-col gap-3">
            <span className="flex size-12 items-center justify-center rounded-lg bg-success-bg text-success-fg">
              <CircleCheck size={24} />
            </span>
            <h1 className="text-3xl leading-9.5 font-semibold tracking-[-0.3px]">Email verified</h1>
            <p className="text-sm leading-5 text-content-secondary">
              Your ResolveX workspace is active. Choose a plan to continue.
            </p>
          </div>
          <Link to="/choose-plan" className="block">
            <Button size="lg" className="w-full">
              Continue to choose a plan
              <ArrowRight size={20} />
            </Button>
          </Link>
        </>
      )}

      {outcome.state === 'failed' && <FailedState message={outcome.message} />}
    </AuthLayout>
  )
}

function FailedState({ message }: { message: string }) {
  const [email, setEmail] = useState('')
  const [sending, setSending] = useState(false)
  const [result, setResult] = useState<{ ok: boolean; text: string } | null>(null)

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault()
    setSending(true)
    setResult(null)
    try {
      await resendVerificationEmail(email.trim())
      setResult({ ok: true, text: 'If that email is waiting for verification, we sent a new link.' })
    } catch (error) {
      setResult({ ok: false, text: error instanceof Error ? error.message : 'Something went wrong' })
    } finally {
      setSending(false)
    }
  }

  return (
    <>
      <div className="flex flex-col gap-3">
        <span className="flex size-12 items-center justify-center rounded-lg bg-danger-bg text-danger-fg">
          <CircleAlert size={24} />
        </span>
        <h1 className="text-3xl leading-9.5 font-semibold tracking-[-0.3px]">
          We couldn’t verify your email
        </h1>
        <p className="text-sm leading-5 text-content-secondary">{message}</p>
      </div>

      <form onSubmit={handleSubmit} noValidate className="flex flex-col gap-4">
        <Input
          label="Work email"
          type="email"
          placeholder="marcus@spicegarden.lk"
          value={email}
          onChange={(event) => setEmail(event.target.value)}
        />
        <Button type="submit" size="lg" className="w-full" loading={sending} disabled={!email.trim()}>
          Send a new link
        </Button>
        {result && (
          <p
            role="status"
            className={
              result.ok
                ? 'rounded-md border border-success-border bg-success-bg px-3 py-2 text-sm text-success-fg'
                : 'rounded-md border border-danger-border bg-danger-bg px-3 py-2 text-sm text-danger-fg'
            }
          >
            {result.text}
          </p>
        )}
      </form>

      <p className="flex gap-1 text-[13px] leading-4.5 text-content-secondary">
        Need to start over?
        <Link to="/register" className="font-semibold text-content-link hover:underline">
          Create an account
        </Link>
      </p>
    </>
  )
}
