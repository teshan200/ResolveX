import { zodResolver } from '@hookform/resolvers/zod'
import { Mail, Send } from 'lucide-react'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Button, Input } from '../../components/ui'
import { requestPasswordReset } from '../../services/authService'
import { forgotPasswordSchema } from './schema'
import type { ForgotPasswordFormValues } from './schema'

export function ForgotPasswordForm() {

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<ForgotPasswordFormValues>({
    resolver: zodResolver(forgotPasswordSchema),
    defaultValues: { email: '' },
  })

  const [sentTo, setSentTo] = useState<string | null>(null)
  const [failure, setFailure] = useState<string | null>(null)

  const onSubmit = async (values: ForgotPasswordFormValues) => {
    setFailure(null)
    try {
      await requestPasswordReset(values.email)
      setSentTo(values.email)
    } catch (error) {
      setFailure(error instanceof Error ? error.message : 'Something went wrong')
    }
  }

  // The same message whether or not the address has an account.
  if (sentTo) {
    return (
      <p role="status" className="rounded-md border border-success-border bg-success-bg px-3 py-2 text-sm text-success-fg">
        If {sentTo} has an account, a reset link is on its way. It works for 1 hour.
      </p>
    )
  }

  return (
    <form onSubmit={handleSubmit(onSubmit)} noValidate className="flex flex-col gap-6">
      <Input
        label="Work email"
        type="email"
        placeholder="admin@spicegarden.lk"
        leadingIcon={<Mail size={18} />}
        error={errors.email?.message}
        {...register('email')}
      />
      {failure && <p role="alert" className="text-sm text-danger-fg">{failure}</p>}
      <Button type="submit" size="lg" className="w-full" loading={isSubmitting}>
        Send reset link
        <Send size={20} />
      </Button>
    </form>
  )
}
