import { useState } from 'react'
import type { FormEvent } from 'react'
import { LockIcon, SendIcon } from '../../components/icons'
import { AlertBanner, Button } from '../../components/ui'
import { initialAnswers, validateAnswer, validateAnswers } from './answers'
import type { AnswerErrors, AnswerValue, Answers } from './answers'
import { QuestionField } from './QuestionField'
import type { FormQuestion } from './types'

interface DynamicFormProps {
  questions: FormQuestion[]
  /** Called with the validated answers. Throw an Error to show its message above the form. */
  onSubmit: (answers: Answers) => Promise<void>
}

// Renders whatever questions a tenant published, in order, and checks them before sending.
export function DynamicForm({ questions, onSubmit }: DynamicFormProps) {
  const [answers, setAnswers] = useState<Answers>(() => initialAnswers(questions))
  const [errors, setErrors] = useState<AnswerErrors>({})
  const [submitted, setSubmitted] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [serverError, setServerError] = useState<string | null>(null)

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

    setSubmitting(true)
    try {
      await onSubmit(answers)
    } catch (error) {
      setServerError(error instanceof Error ? error.message : 'Something went wrong. Please try again.')
      setSubmitting(false)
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
