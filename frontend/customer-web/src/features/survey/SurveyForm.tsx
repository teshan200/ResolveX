import { useState } from 'react'
import { CheckCircleIcon, XCircleIcon } from '../../components/icons'
import { ChoiceTile, FormCard, StarRating, StatusBadge } from '../../components/ui'
import type { CaseDetail } from '../tracking/types'

type Resolved = 'yes' | 'no'

export function SurveyForm({ detail }: { detail: CaseDetail }) {
  // Both answers start selected, as in the design: 1 star and "Yes".
  const [satisfaction, setSatisfaction] = useState(1)
  const [resolved, setResolved] = useState<Resolved>('yes')

  const where = detail.table ? ` at Table ${detail.table}` : ''

  return (
    <div className="flex flex-col gap-3 p-4">
      <div className="flex items-center gap-2">
        <span className="font-mono text-xs/4 font-medium text-content-secondary">
          Case {detail.caseId}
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
        <div role="radiogroup" aria-label="Was your issue fully resolved?" className="grid grid-cols-2 gap-2">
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
    </div>
  )
}
