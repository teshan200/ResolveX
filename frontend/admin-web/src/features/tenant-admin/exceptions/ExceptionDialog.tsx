import { useState } from 'react'
import { Plus, Trash2 } from 'lucide-react'
import { AlertBanner, Button, IconButton, Input, Modal, Toggle } from '../../../components/ui'
import { ApiError } from '../../../services/api'
import { createClosureDate, updateClosureDate } from '../../../services/closureDateService'
import type { ClosureDate } from '../../../services/closureDateService'
import { TimeField } from '../TimeField'
import { pickerTime, to24Hour } from '../times'

const MAX_PERIODS = 6
const MAX_REMARKS = 200

/** Today in Sri Lanka, as "2027-01-04". The server applies the same rule. */
const today = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Colombo' }).format(new Date())

interface Period {
  key: string
  from: string
  to: string
}

const newPeriod = (): Period => ({ key: crypto.randomUUID(), from: '08:00 AM', to: '09:00 AM' })

/** The times already saved, or one empty row for a new or all-day exception. */
const initialPeriods = (closure?: ClosureDate): Period[] =>
  closure?.periods.length
    ? closure.periods.map((p) => ({ key: crypto.randomUUID(), from: pickerTime(p.from), to: pickerTime(p.to) }))
    : [newPeriod()]

interface ExceptionDialogProps {
  /** The exception being edited; leave out to add one. */
  closure?: ClosureDate
  onClose: () => void
  onSaved: () => void
}

/** "Add exception" and "Edit exception". Mounted only while open, so it always starts from the saved values. */
export function ExceptionDialog({ closure, onClose, onSaved }: ExceptionDialogProps) {
  const [date, setDate] = useState(closure?.date ?? '')
  const [allDay, setAllDay] = useState(closure?.allDay ?? true)
  const [periods, setPeriods] = useState<Period[]>(() => initialPeriods(closure))
  const [remarks, setRemarks] = useState(closure?.remarks ?? '')
  const [saving, setSaving] = useState(false)
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [problem, setProblem] = useState('')

  // A message about a value no longer holds once that value changes.
  const clearErrors = () => {
    setErrors({})
    setProblem('')
  }

  const update = (key: string, patch: Partial<Period>) => {
    clearErrors()
    setPeriods((rows) => rows.map((row) => (row.key === key ? { ...row, ...patch } : row)))
  }

  async function save() {
    clearErrors()
    if (!date) {
      setErrors({ date: 'Choose a date' })
      return
    }
    setSaving(true)
    try {
      const input = {
        date,
        allDay,
        periods: allDay ? [] : periods.map((p) => ({ from: to24Hour(p.from), to: to24Hour(p.to) })),
        remarks: remarks.trim(),
      }
      await (closure ? updateClosureDate(closure.id, input) : createClosureDate(input))
      onSaved()
    } catch (error) {
      const fields = error instanceof ApiError ? error.fieldErrors : {}
      setErrors(fields)
      // A message that belongs to no field on this dialog goes on top.
      if (!fields.date && !fields.periods && !fields.remarks) {
        setProblem(error instanceof Error ? error.message : 'Something went wrong. Please try again.')
      }
      setSaving(false)
    }
  }

  return (
    <Modal
      open
      title={closure ? 'Edit exception' : 'Add exception'}
      onClose={onClose}
      topClass="pt-20"
      footer={
        <>
          <Button variant="outline" onClick={onClose}>
            Cancel
          </Button>
          <Button loading={saving} onClick={save}>
            {closure ? 'Save changes' : 'Save exception'}
          </Button>
        </>
      }
    >
      {problem && <AlertBanner title="Not saved" description={problem} />}
      <Input
        label="Date"
        type="date"
        min={today()}
        value={date}
        onChange={(e) => {
          clearErrors()
          setDate(e.target.value)
        }}
        error={errors.date}
      />
      <Toggle
        checked={allDay}
        onChange={(checked) => {
          clearErrors()
          setAllDay(checked)
        }}
        label="Closed entire day"
      />
      {!allDay && (
        <fieldset className="flex flex-col gap-2">
          <legend className="mb-2 text-[13px] leading-4.5 font-medium">Closed times</legend>
          {periods.map((period, i) => (
            <div key={period.key} className="flex items-center gap-2">
              <TimeField
                label={`Period ${i + 1} from`}
                value={period.from}
                onChange={(from) => update(period.key, { from })}
                className="w-auto flex-1"
              />
              <span className="text-sm text-content-secondary">to</span>
              <TimeField
                label={`Period ${i + 1} to`}
                value={period.to}
                onChange={(to) => update(period.key, { to })}
                className="w-auto flex-1"
              />
              <IconButton
                icon={Trash2}
                label={`Remove period ${i + 1}`}
                size="sm"
                disabled={periods.length === 1}
                className="disabled:cursor-not-allowed disabled:opacity-40"
                onClick={() => {
                  clearErrors()
                  setPeriods((rows) => rows.filter((row) => row.key !== period.key))
                }}
              />
            </div>
          ))}
          {errors.periods && <p className="text-xs text-danger-fg">{errors.periods}</p>}
          {periods.length < MAX_PERIODS && (
            <Button
              variant="ghost"
              size="sm"
              className="self-start"
              onClick={() => setPeriods((rows) => [...rows, newPeriod()])}
            >
              <Plus size={16} aria-hidden />
              Add another time
            </Button>
          )}
        </fieldset>
      )}
      <Input
        label="Remarks (optional)"
        placeholder="Poya day"
        maxLength={MAX_REMARKS}
        value={remarks}
        onChange={(e) => setRemarks(e.target.value)}
        error={errors.remarks}
      />
    </Modal>
  )
}
