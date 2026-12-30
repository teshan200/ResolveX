import { useState } from 'react'
import type { FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { CheckCircleIcon, SendIcon, XCircleIcon } from '../../components/icons'
import {
  AlertBanner,
  Button,
  ChoiceTile,
  FormCard,
  ScaleRating,
  StarRating,
  StatusBadge,
  Textarea,
} from '../../components/ui'
import { submitSurvey } from '../../services/surveyService'
import type { CaseDetail } from '../tracking/types'
import { MAX_SURVEY_COMMENT } from './types'

type Resolved = 'yes' | 'no'

export function SurveyForm({ detail }: { detail: CaseDetail }) {
  const navigate = useNavigate()

  // Every answer starts selected, as in the design: 1 star, "Yes" and 1 on the 0 to 10 scale.
  const [satisfaction, setSatisfaction] = useState(1)
  const [resolved, setResolved] = useState<Resolved>('yes')
  const [visitAgain, setVisitAgain] = useState(1)
  const [comment, setComment] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const where = detail.table ? ` at Table ${detail.table}` : ''

  const onSubmit = async (event: FormEvent) => {
    event.preventDefault()
    setSubmitting(true)
    setError(null)
    try {
      await submitSurvey(detail.caseId, {
        satisfaction,
        fullyResolved: resolved === 'yes',
        visitAgain,
        comment: comment.trim(),
      })
      navigate(`/survey/${detail.caseId}/thanks`, {
        state: { branch: detail.branch, caseId: detail.caseId },
      })
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Something went wrong. Please try again.')
      setSubmitting(false)
    }
  }

  return (
    <form onSubmit={onSubmit} noValidate className="flex flex-1 flex-col">
      <div className="flex flex-col gap-3 p-4">
        <div className="flex items-center gap-2">
          <span className="font-mono text-xs/4 font-medium text-content-secondary">
            Tracking ID {detail.caseId}
          </span>
          {/* The survey only exists once a case is resolved, so the chip always says so. */}
          <StatusBadge status="Resolved" icon={<CheckCircleIcon />} />
        </div>

        <div className="flex flex-col gap-2">
          <h1 className="text-2xl/8 font-semibold tracking-tight text-content">How did we do?</h1>
          <p className="text-sm/5 text-content-secondary">
            We resolved your {detail.issueLabel} issue{where}. Take 30 seconds to tell us how we
            handled it.
          </p>
        </div>

        {error && <AlertBanner title="We couldn’t send your feedback" description={error} />}

        <FormCard title="How satisfied are you with how we handled it?">
          <StarRating
            label="Satisfaction with how we handled it"
            value={satisfaction}
            onChange={setSatisfaction}
            lowLabel="Not at all"
            highLabel="Delighted"
            tone="brand"
          />
        </FormCard>

        <FormCard title="Was your issue fully resolved?">
          <div
            role="radiogroup"
            aria-label="Was your issue fully resolved?"
            className="grid grid-cols-2 gap-2"
          >
            <ChoiceTile
              role="radio"
              label="Yes"
              icon={<CheckCircleIcon />}
              selected={resolved === 'yes'}
              onToggle={() => setResolved('yes')}
            />
            <ChoiceTile
              role="radio"
              label="Not really"
              icon={<XCircleIcon />}
              selected={resolved === 'no'}
              onToggle={() => setResolved('no')}
            />
          </div>
        </FormCard>

        <FormCard title="How likely are you to visit us again?">
          <ScaleRating
            label="How likely are you to visit us again?"
            value={visitAgain}
            onChange={setVisitAgain}
            min={0}
            max={10}
            lowLabel="Not likely"
            highLabel="Very likely"
          />
        </FormCard>

        <FormCard>
          <Textarea
            label="Anything else? (optional)"
            hint="Goes to the branch manager"
            maxLength={MAX_SURVEY_COMMENT}
            count={comment.length}
            value={comment}
            onChange={(event) => setComment(event.target.value)}
          />
        </FormCard>
      </div>

      <div className="sticky bottom-0 mt-auto border-t border-line-subtle bg-surface p-4">
        <Button type="submit" size="lg" loading={submitting} className="w-full text-base">
          {submitting ? 'Submitting…' : 'Submit feedback'}
          {!submitting && <SendIcon className="size-5" />}
        </Button>
      </div>
    </form>
  )
}
