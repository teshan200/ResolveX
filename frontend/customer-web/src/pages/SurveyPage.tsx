import { useEffect, useState } from 'react'
import { Navigate, useParams } from 'react-router-dom'
import { SurveyForm } from '../features/survey/SurveyForm'
import type { CaseDetail } from '../features/tracking/types'
import { getCase } from '../services/trackingService'

type LoadState = { status: 'loading' } | { status: 'ready'; detail: CaseDetail } | { status: 'error' }

export function SurveyPage() {
  const { caseId = '' } = useParams()
  const [load, setLoad] = useState<LoadState>({ status: 'loading' })

  useEffect(() => {
    let cancelled = false
    getCase(caseId)
      .then((detail) => !cancelled && setLoad({ status: 'ready', detail }))
      .catch(() => !cancelled && setLoad({ status: 'error' }))
    return () => {
      cancelled = true
    }
  }, [caseId])

  // The survey link points at a case that does not exist: send the guest to the lookup.
  if (load.status === 'error') return <Navigate to="/track" replace state={{ caseId }} />

  if (load.status === 'loading') {
    return (
      <div className="p-4">
        <div aria-busy className="h-72 animate-pulse motion-reduce:animate-none rounded-xl bg-muted" />
      </div>
    )
  }

  // Keyed by case so a different case starts with a fresh survey.
  return <SurveyForm key={load.detail.caseId} detail={load.detail} />
}
