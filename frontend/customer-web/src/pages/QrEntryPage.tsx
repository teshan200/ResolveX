import { useEffect, useState } from 'react'
import { Navigate, useNavigate, useParams } from 'react-router-dom'
import { AlertBanner, Button } from '../components/ui'
import type { Answers } from '../features/forms/answers'
import { DynamicForm } from '../features/forms/DynamicForm'
import { FormSkeleton } from '../features/forms/FormSkeleton'
import type { FormProtection, PublicQr } from '../features/forms/types'
import { ApiError } from '../services/apiClient'
import { getPublicQr } from '../services/qrService'
import { newIdempotencyKey, submitResponse } from '../services/submissionService'
import { useHeaderBranding } from '../layout/headerBranding'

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
  // One key per visit to this form: a double tap or a retry reuses it, so only one submission is saved.
  const [idempotencyKey] = useState(newIdempotencyKey)

  // The header names the branch the QR code belongs to. The API does not return the company yet.
  useHeaderBranding(
    load.status === 'ready'
      ? { title: load.qr.branch }
      : load.status === 'loading'
        ? { title: '', loading: true }
        : null,
  )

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
    return <FormSkeleton />
  }

  const { qr } = load

  const handleSubmit = async (answers: Answers, protection: FormProtection) => {
    try {
      const receipt = await submitResponse(qr, answers, idempotencyKey, protection)
      navigate(`/feedback/${code}/success`, { state: receipt })
    } catch (err) {
      // Too many submissions from this device: that has its own screen. Anything else shows above the form.
      if (err instanceof ApiError && err.status === 429) {
        navigate('/rate-limited', { replace: true, state: { waitSeconds: err.retryAfterSeconds } })
        return
      }
      if (err instanceof ApiError && err.status === 409) {
        throw new Error('This form was just updated. Please reload the page and try again.', { cause: err })
      }
      throw err
    }
  }

  // Keyed by code so a different QR starts with a fresh form.
  return <DynamicForm key={code} questions={qr.questions} onSubmit={handleSubmit} />
}
