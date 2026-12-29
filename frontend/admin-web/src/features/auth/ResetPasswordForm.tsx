import { zodResolver } from '@hookform/resolvers/zod'
import { Eye, EyeOff, Lock } from 'lucide-react'
import { useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { Button, Input } from '../../components/ui'
import { ApiError } from '../../services/api'
import { resetPassword } from '../../services/authService'
import { PasswordRequirements } from './PasswordRequirements'
import { resetPasswordSchema } from './schema'
import type { ResetPasswordFormValues } from './schema'

export function ResetPasswordForm() {
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const inviteToken = searchParams.get('token')
  const resetToken = searchParams.get('reset')
  const [showPassword, setShowPassword] = useState(false)

  const {
    register,
    handleSubmit,
    setError,
    control,
    formState: { errors, isValid, isSubmitting },
  } = useForm<ResetPasswordFormValues>({
    resolver: zodResolver(resetPasswordSchema),
    mode: 'onChange',
    defaultValues: { password: '', confirmPassword: '' },
  })

  const password = useWatch({ control, name: 'password' })
  const confirmPassword = useWatch({ control, name: 'confirmPassword' })

  const onSubmit = async (values: ResetPasswordFormValues) => {
    try {
      await resetPassword(values.password, inviteToken, resetToken)
      navigate('/login')
    } catch (error) {
      // A link can be used once, can expire, and the password can be refused: say which.
      const problem = error instanceof ApiError ? error : null
      setError('password', {
        type: 'custom',
        message: problem?.fieldErrors.password ?? problem?.fieldErrors.token ?? problem?.message ?? 'Something went wrong. Please try again.',
      })
    }
  }

  return (
    <form onSubmit={handleSubmit(onSubmit)} noValidate className="flex flex-col gap-6">
      <Input
        label="New password"
        type={showPassword ? 'text' : 'password'}
        placeholder="••••••••••••"
        leadingIcon={<Lock size={18} />}
        error={errors.password?.type === 'custom' ? errors.password.message : undefined}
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
        {...register('password')}
      />

      <PasswordRequirements password={password} />

      <Input
        label="Confirm password"
        type="password"
        placeholder="••••••••••••"
        leadingIcon={<Lock size={18} />}
        error={confirmPassword ? errors.confirmPassword?.message : undefined}
        {...register('confirmPassword')}
      />

      <Button type="submit" size="lg" className="w-full" disabled={!isValid} loading={isSubmitting}>
        Update password
      </Button>
    </form>
  )
}
