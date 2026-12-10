import { useEffect, useState } from 'react'
import { Navigate, useNavigate, useParams } from 'react-router-dom'
import { AlertBanner, Button } from '../components/ui'
import type { Answers, ContactAnswer } from '../features/forms/answers'
import { DynamicForm } from '../features/forms/DynamicForm'
import type { PublicQr } from '../features/forms/types'
import { ApiError } from '../services/apiClient'
import { getPublicQr } from '../services/qrService'
import { useHeaderBranding } from '../layout/headerBranding'
import { registerCase } from '../mocks/cases'
import type { FeedbackReceipt } from '../services/feedbackService'

type LoadState =
  | { status: 'loading' }
  | { status: 'ready'; qr: PublicQr }
  | { status: 'failed'; httpStatus: number; message: string }

// The page a scanned QR code opens (/f/<public code>). It asks feedback-service for the live form
// and sends the guest to the matching screen when that is not possible.
export function QrEntryPage() {
  const { code = '' } = useParams()
  const navigate = useNavigate()
  const [load, setLoad] = useState<LoadState>({ status: 'loading' })
  const [attempt, setAttempt] = useState(0)

  // The header names the branch the QR code belongs to. The API does not return the company yet.
  useHeaderBranding(load.status === 'ready' ? { title: load.qr.branch } : null)

  useEffect(() => {
    let cancelled = false
    getPublicQr(code)
      .then((qr) => !cancelled && setLoad({ status: 'ready', qr }))
      .catch((err: unknown) => {
        if (cancelled) return
        const httpStatus = err instanceof ApiError ? err.status : 0
        const message = err instanceof Error ? err.message : 'Something went wrong.'
        setLoad({ status: 'failed', httpStatus, message })
      })
    return () => {
      cancelled = true
    }
  }, [code, attempt])

  if (load.status === 'failed') {
    // 404: unknown, disabled, or its form is not published. 429: too many requests from this device.
    if (load.httpStatus === 404) {
      return <Navigate to={`/invalid-qr?qr=${encodeURIComponent(code)}`} replace />
    }
    if (load.httpStatus === 429) return <Navigate to="/rate-limited" replace />

    return (
      <div className="flex flex-col gap-3 p-4">
        <AlertBanner title="We couldn’t load this form" description={load.message} />
        <Button
          variant="outline"
          size="lg"
          className="w-full text-base"
          onClick={() => {
            setLoad({ status: 'loading' })
            setAttempt((value) => value + 1)
          }}
        >
          Try again
        </Button>
      </div>
    )
  }

  if (load.status === 'loading') {
    return <div aria-busy className="m-4 h-96 animate-pulse rounded-xl bg-muted" />
  }

  const { qr } = load

  // Placeholder until the next commit sends the answers to the service: it gives the success screen a
  // demo case so the guest can carry on to tracking.
  const handleSubmit = async (answers: Answers) => {
    await new Promise((resolve) => setTimeout(resolve, 800))
    console.info('Mock: answers for form version', qr.versionId, answers)

    const contact = qr.questions
      .filter((question) => question.type === 'contact')
      .map((question) => answers[question.id] as ContactAnswer)
      .find((value) => value?.name || value?.contact)
    const receipt: FeedbackReceipt = {
      caseId: 'RX-1042',
      branch: qr.branch,
      table: null,
      name: contact?.name || null,
      email: contact?.contact.includes('@') ? contact.contact : null,
    }
    registerCase({ caseId: receipt.caseId, submittedAt: new Date().toISOString() })
    navigate(`/feedback/${code}/success`, { state: receipt })
  }

  // Keyed by code so a different QR starts with a fresh form.
  return <DynamicForm key={code} questions={qr.questions} onSubmit={handleSubmit} />
}
