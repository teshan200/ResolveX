import { useState } from 'react'
import type { ReactNode } from 'react'
import { Button, Input, Modal, Textarea } from '../../components/ui'

export interface CompanyActionValues {
  reason: string
  days: number
}

interface CompanyActionModalProps {
  title: string
  description: ReactNode
  confirmLabel: string
  destructive?: boolean
  // Ask how many days to add.
  askDays?: { max: number }
  // The text that must be typed before the button works.
  confirmPhrase?: string
  onClose: () => void
  onConfirm: (values: CompanyActionValues) => Promise<void>
}

// Render only while open, so the form always starts empty.
export function CompanyActionModal({
  title,
  description,
  confirmLabel,
  destructive,
  askDays,
  confirmPhrase,
  onClose,
  onConfirm,
}: CompanyActionModalProps) {
  const [reason, setReason] = useState('')
  const [days, setDays] = useState('7')
  const [confirmation, setConfirmation] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [showErrors, setShowErrors] = useState(false)
  const [failure, setFailure] = useState('')

  const dayCount = Number(days)
  const daysValid = !askDays || (Number.isInteger(dayCount) && dayCount >= 1 && dayCount <= askDays.max)
  const phraseValid = !confirmPhrase || confirmation.trim().toUpperCase() === confirmPhrase.toUpperCase()

  const submit = async () => {
    if (!reason.trim() || !daysValid || !phraseValid) {
      setShowErrors(true)
      return
    }
    setSubmitting(true)
    setFailure('')
    try {
      await onConfirm({ reason: reason.trim(), days: dayCount })
    } catch (error) {
      setFailure(error instanceof Error ? error.message : 'Something went wrong. Please try again.')
      setSubmitting(false)
    }
  }

  return (
    <Modal
      open
      title={title}
      onClose={onClose}
      footer={
        <>
          <Button variant="outline" className="font-semibold!" onClick={onClose}>
            Cancel
          </Button>
          <Button
            variant={destructive ? 'destructive' : undefined}
            className="font-semibold!"
            loading={submitting}
            onClick={submit}
          >
            {confirmLabel}
          </Button>
        </>
      }
    >
      <p className="text-sm leading-5 text-content-secondary">{description}</p>
      <div className="flex flex-col gap-4">
        {askDays && (
          <Input
            label={`Extra days (up to ${askDays.max})`}
            type="number"
            min={1}
            max={askDays.max}
            value={days}
            error={showErrors && !daysValid ? `Enter a whole number from 1 to ${askDays.max}.` : undefined}
            onChange={(event) => setDays(event.target.value)}
          />
        )}
        <Textarea
          label="Reason (kept in the audit log)"
          maxLength={500}
          rows={3}
          value={reason}
          error={showErrors && !reason.trim() ? 'Enter a reason.' : undefined}
          onChange={(event) => setReason(event.target.value)}
        />
        {confirmPhrase && (
          <Input
            label={`Type ${confirmPhrase.toUpperCase()} to confirm`}
            value={confirmation}
            error={showErrors && !phraseValid ? 'The name does not match.' : undefined}
            onChange={(event) => setConfirmation(event.target.value)}
          />
        )}
      </div>
      {failure && (
        <p role="alert" className="text-[13px] leading-4.5 text-danger-text">
          {failure}
        </p>
      )}
    </Modal>
  )
}
