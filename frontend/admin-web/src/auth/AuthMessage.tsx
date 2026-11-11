import { useAsgardeo } from '@asgardeo/react'
import { Link } from 'react-router-dom'
import { AuthLayout } from '../layout/AuthLayout'

// A full-page message used while signing in and whenever an account cannot continue.
export function AuthMessage({
  title,
  message,
  busy = false,
  actions = false,
}: {
  title: string
  message?: string
  busy?: boolean
  actions?: boolean
}) {
  const { signOut } = useAsgardeo()

  return (
    <AuthLayout>
      <div className="flex flex-col gap-3" role={busy ? 'status' : undefined}>
        <h1 className="text-3xl leading-9.5 font-semibold tracking-[-0.3px]">{title}</h1>
        {message && <p className="text-sm leading-5 text-content-secondary">{message}</p>}
        {actions && (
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
        )}
      </div>
    </AuthLayout>
  )
}
