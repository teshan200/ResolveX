import { useNavigate } from 'react-router-dom'
import { CalendarIcon } from '../components/icons'
import { Button } from '../components/ui'
import { mockBranding } from '../mocks/branding'

// Surveys stay open this many days after the case is resolved.
const SURVEY_OPEN_DAYS = 7

export function SurveyExpiredPage() {
  const navigate = useNavigate()

  return (
    <div className="flex flex-col items-center gap-3 px-4 pt-24 pb-4 text-center">
      <span className="flex size-[72px] items-center justify-center rounded-full bg-info-bg">
        <span className="flex size-[52px] items-center justify-center rounded-full bg-blue-100 text-info-solid">
          <CalendarIcon className="size-6" />
        </span>
      </span>

      <div className="flex flex-col gap-2 pt-2">
        <h1 className="text-2xl/8 font-semibold tracking-tight text-content">
          This survey has closed
        </h1>
        <p className="max-w-72 text-sm/5 text-content-secondary">
          Post-resolution surveys stay open for {SURVEY_OPEN_DAYS} days. Thanks for dining with{' '}
          {mockBranding.restaurant}.
        </p>
      </div>

      <Button
        variant="ghost"
        size="lg"
        className="text-base text-content-secondary"
        onClick={() => navigate('/track')}
      >
        Track my case
      </Button>
    </div>
  )
}
