import { zodResolver } from '@hookform/resolvers/zod'
import { ArrowRight, Eye, EyeOff, Lock, Mail } from 'lucide-react'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link } from 'react-router-dom'
import { useAuth } from '../../auth/useAuth'
import { Button, Checkbox, Input } from '../../components/ui'
import { loginSchema } from './schema'
import type { LoginFormValues } from './schema'

// The password goes straight to Asgardeo, which checks it. This form only collects it.
export function LoginForm() {
  const { signIn } = useAuth()
  const [showPassword, setShowPassword] = useState(false)
  const [serverError, setServerError] = useState<string | null>(null)

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<LoginFormValues>({
    resolver: zodResolver(loginSchema),
    defaultValues: { email: '', password: '', remember: true },
  })

  // On success the session changes and the login page moves on to the right area by itself.
  const onSubmit = async (values: LoginFormValues) => {
    setServerError(null)
    try {
      await signIn(values.email, values.password)
    } catch (error) {
      setServerError(error instanceof Error ? error.message : 'Something went wrong')
    }
  }

  return (
    <form onSubmit={handleSubmit(onSubmit)} noValidate className="flex flex-col gap-6">
      <div className="flex flex-col gap-4">
        <Input
          label="Work email"
          type="email"
          placeholder="admin@spicegarden.lk"
          leadingIcon={<Mail size={18} />}
          error={errors.email?.message}
          {...register('email')}
        />
        <Input
          label="Password"
          type={showPassword ? 'text' : 'password'}
          placeholder="••••••••••••"
          leadingIcon={<Lock size={18} />}
          trailing={
            <button
              type="button"
              aria-label={showPassword ? 'Hide password' : 'Show password'}
              className="cursor-pointer"
              onClick={() => setShowPassword((visible) => !visible)}
            >
              {showPassword ? <EyeOff size={18} /> : <Eye size={18} />}
            </button>
          }
          error={errors.password?.message}
          {...register('password')}
        />
        <div className="flex items-center justify-between">
          <Checkbox label="Keep me signed in" {...register('remember')} />
          <Link
            to="/forgot-password"
            className="text-[13px] leading-4.5 font-semibold text-content-link hover:underline"
          >
            Forgot password?
          </Link>
        </div>
      </div>

      {serverError && (
        <p
          role="alert"
          className="rounded-md border border-danger-border bg-danger-bg px-3 py-2 text-sm text-danger-fg"
        >
          {serverError}
        </p>
      )}

      <Button type="submit" size="lg" className="w-full" loading={isSubmitting}>
        Log in
        <ArrowRight size={20} />
      </Button>
    </form>
  )
}
