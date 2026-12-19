import { Navigate, useLocation, useNavigate, useParams } from 'react-router-dom'
import { SmileIcon } from '../components/icons'
import { Button } from '../components/ui'

interface ThanksState {
  branch: string
  caseId: string
}

export function SurveyThankYouPage() {
  const { caseId = '' } = useParams()
  const state = useLocation().state as ThanksState | null
  const navigate = useNavigate()

  // Opened directly (not after submitting): there is nothing to thank for, so show the survey.
  if (!state) return <Navigate to={`/survey/${caseId}`} replace />

  return (
    <div className="flex flex-col gap-5 px-4 pt-10 pb-4">
      <div className="flex flex-col items-center gap-3 text-center">
        <span className="flex size-[72px] items-center justify-center rounded-full bg-brand-muted">
          <span className="flex size-[52px] items-center justify-center rounded-full bg-brand text-on-brand">
            <SmileIcon className="size-[26px]" />
          </span>
        </span>
        <h1 className="text-2xl/8 font-semibold tracking-tight text-content">
          Thanks for helping us improve
        </h1>
        <p className="max-w-80 text-sm/5 text-content-secondary">
          Your feedback goes straight to the {state.branch} manager and head chef.
        </p>
      </div>

      {/* A web page cannot close itself reliably, so Close returns to the case. */}
      <Button
        variant="ghost"
        size="lg"
        className="w-full text-base text-content-secondary"
        onClick={() => navigate(`/track/${state.caseId}`)}
      >
        Close
      </Button>
    </div>
  )
}
