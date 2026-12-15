import { useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { LockIcon, SendIcon } from '../../components/icons'
import { AlertBanner, Button } from '../../components/ui'
import { ApiError } from '../../services/apiClient'
import { initialAnswers, validateAnswer, validateAnswers } from './answers'
import type { AnswerErrors, AnswerValue, Answers } from './answers'
import { QuestionField } from './QuestionField'
import type { FormProtection, FormQuestion } from './types'
import { TURNSTILE_SITE_KEY } from './turnstile'
import { TurnstileWidget } from './TurnstileWidget'

interface DynamicFormProps {
  questions: FormQuestion[]
  /** Called with the validated answers. Throw an Error to show its message above the form. */
  onSubmit: (answers: Answers, protection: FormProtection) => Promise<void>
}

// Renders whatever questions a tenant published, in order, and checks them before sending.
export function DynamicForm({ questions, onSubmit }: DynamicFormProps) {
  const [answers, setAnswers] = useState<Answers>(() => initialAnswers(questions))
  const [errors, setErrors] = useState<AnswerErrors>({})
  const [submitted, setSubmitted] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [serverError, setServerError] = useState<string | null>(null)
  // When the form appeared, and the hidden trap field. See FormProtection.
  const [openedAt] = useState(() => performance.now())
  const trap = useRef<HTMLInputElement>(null)
  // The "I am not a robot" token. It works once, so a new one is asked for after every send attempt.
  const [captchaToken, setCaptchaToken] = useState<string | null>(null)
  const [captchaResets, setCaptchaResets] = useState(0)

  const errorCount = Object.keys(errors).length

  const change = (question: FormQuestion, value: AnswerValue) => {
    setAnswers((current) => ({ ...current, [question.id]: value }))
    // Before the first submit stay quiet; after it, keep each error up to date as the guest fixes it.
    if (submitted) {
      const message = validateAnswer(question, value)
      setErrors((current) => {
        const next = { ...current }
        if (message) next[question.id] = message
        else delete next[question.id]
        return next
      })
    }
  }

  // The server checks everything again (photos, the bot check, how fast the form was sent). Mistakes it names by
  // question are shown at that question; anything else is shown above the form.
  const showServerError = (error: unknown) => {
    if (!(error instanceof ApiError) || Object.keys(error.errors).length === 0) {
      setServerError(error instanceof Error ? error.message : 'Something went wrong. Please try again.')
      return
    }

    const ids = new Set(questions.map((question) => question.id))
    const perQuestion: AnswerErrors = {}
    let general: string | null = null
    for (const [key, message] of Object.entries(error.errors)) {
      const id = key.startsWith('file:') ? key.slice('file:'.length) : key
      if (ids.has(id)) perQuestion[id] = message
      else general ??= message
    }

    setErrors(perQuestion)
    setServerError(general ?? (Object.keys(perQuestion).length > 0 ? null : error.message))
    const first = questions.find((question) => perQuestion[question.id])
    if (first) {
      document
        .getElementById(`question-${first.id}`)
        ?.scrollIntoView({ behavior: 'smooth', block: 'center' })
    }
  }

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault()
    setSubmitted(true)
    setServerError(null)

    const found = validateAnswers(questions, answers)
    setErrors(found)
    const firstInvalid = questions.find((question) => found[question.id])
    if (firstInvalid) {
      document
        .getElementById(`question-${firstInvalid.id}`)
        ?.scrollIntoView({ behavior: 'smooth', block: 'center' })
      return
    }

    if (TURNSTILE_SITE_KEY && !captchaToken) {
      setServerError('Please wait a moment for the security check to finish, then send again.')
      return
    }

    setSubmitting(true)
    try {
      await onSubmit(answers, {
        website: trap.current?.value ?? '',
        fillMillis: Math.round(performance.now() - openedAt),
        captchaToken: captchaToken ?? undefined,
      })
    } catch (error) {
      showServerError(error)
      setSubmitting(false)
      // The token is used up whether or not the send worked; ask for a new one for the next try.
      setCaptchaResets((value) => value + 1)
    }
  }

  return (
    <form onSubmit={handleSubmit} noValidate className="flex flex-1 flex-col">
      <div className="flex flex-col gap-3 p-4">
        {submitted && errorCount > 0 && (
          <AlertBanner
            title={`Please fix ${errorCount} ${errorCount === 1 ? 'thing' : 'things'} before submitting`}
            description="We’ve highlighted the questions that need your attention."
          />
        )}
        {serverError && <AlertBanner title="We couldn’t send your feedback" description={serverError} />}

        {questions.map((question) => (
          <QuestionField
            key={question.id}
            question={question}
            value={answers[question.id]}
            error={errors[question.id]}
            onChange={(value) => change(question, value)}
          />
        ))}

        {TURNSTILE_SITE_KEY && (
          <TurnstileWidget siteKey={TURNSTILE_SITE_KEY} onToken={setCaptchaToken} resetKey={captchaResets} />
        )}

        {/* A trap for scripts: off screen and skipped by keyboard and screen readers, so a person never fills it. */}
        <div aria-hidden="true" className="absolute -left-[9999px] h-0 w-0 overflow-hidden">
          <input ref={trap} type="text" name="website" tabIndex={-1} autoComplete="off" defaultValue="" />
        </div>
      </div>

      <div className="sticky bottom-0 mt-auto flex flex-col items-center gap-2 border-t border-line-subtle bg-surface p-4 pb-[max(1rem,env(safe-area-inset-bottom))]">
        <Button type="submit" size="lg" loading={submitting} className="w-full text-base">
          {submitting ? 'Submitting…' : 'Submit feedback'}
          {!submitting && <SendIcon className="size-5" />}
        </Button>
        <p className="flex items-center gap-1.5 text-xs/4 text-content-tertiary">
          <LockIcon className="size-3" />
          Protected by ResolveX · contact used only for this case
        </p>
      </div>
    </form>
  )
}
