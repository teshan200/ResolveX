import { useState } from 'react'
import { AlertBanner, Button, Modal } from '../../../components/ui'
import { ApiError } from '../../../services/api'
import { deleteClosureDate } from '../../../services/closureDateService'
import type { ClosureDate } from '../../../services/closureDateService'

interface DeleteExceptionDialogProps {
  closure: ClosureDate
  /** The date as the list shows it. */
  label: string
  onClose: () => void
  onDeleted: () => void
}

export function DeleteExceptionDialog({ closure, label, onClose, onDeleted }: DeleteExceptionDialogProps) {
  const [deleting, setDeleting] = useState(false)
  const [problem, setProblem] = useState('')

  async function remove() {
    setDeleting(true)
    setProblem('')
    try {
      await deleteClosureDate(closure.id)
      onDeleted()
    } catch (error) {
      // Already gone (removed elsewhere, or its day has passed): the list only needs reading again.
      if (error instanceof ApiError && error.status === 404) return onDeleted()
      setProblem(error instanceof Error ? error.message : 'Something went wrong. Please try again.')
      setDeleting(false)
    }
  }

  return (
    <Modal
      open
      title="Delete exception?"
      onClose={onClose}
      footer={
        <>
          <Button variant="outline" onClick={onClose}>
            Cancel
          </Button>
          <Button variant="destructive" loading={deleting} onClick={remove}>
            Delete
          </Button>
        </>
      }
    >
      {problem && <AlertBanner title="Not deleted" description={problem} />}
      <p className="text-sm leading-5 text-content-secondary">
        The exception on {label} will be removed, and your branches will follow the weekly schedule that day.
      </p>
    </Modal>
  )
}
