import { useEffect, useState } from 'react'
import { CalendarOff, Pencil, Plus, Trash2 } from 'lucide-react'
import { AlertBanner, Button, IconButton } from '../../../components/ui'
import { listClosureDates } from '../../../services/closureDateService'
import type { ClosureDate } from '../../../services/closureDateService'
import { timeLabel } from '../times'
import { DeleteExceptionDialog } from './DeleteExceptionDialog'
import { ExceptionDialog } from './ExceptionDialog'

/** "Monday, 4 January 2027". UTC on both sides, so the day never shifts with the browser's time zone. */
const dateLabel = (date: string) =>
  new Intl.DateTimeFormat('en-GB', {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
    year: 'numeric',
    timeZone: 'UTC',
  }).format(new Date(`${date}T00:00:00Z`))

const closedLabel = (closure: ClosureDate) =>
  closure.allDay
    ? 'Entire day'
    : closure.periods.map((p) => `${timeLabel(p.from)} – ${timeLabel(p.to)}`).join(', ')

/** Settings → General: the dates the company is closed, apart from the weekly schedule. Saved on their own. */
export function ExceptionsCard() {
  const [closures, setClosures] = useState<ClosureDate[] | null>(null)
  const [problem, setProblem] = useState('')
  // The dialog that is open, if any. 'new' adds an exception.
  const [editing, setEditing] = useState<ClosureDate | 'new' | null>(null)
  const [deleting, setDeleting] = useState<ClosureDate | null>(null)
  // Raised to read the list again, after a save or a failed load.
  const [version, setVersion] = useState(0)

  useEffect(() => {
    let current = true
    listClosureDates()
      .then((list) => {
        if (!current) return
        setClosures(list)
        setProblem('')
      })
      .catch((error: Error) => current && setProblem(error.message))
    return () => {
      current = false
    }
  }, [version])

  return (
    <section aria-label="Exceptions" className="flex flex-col rounded-2xl border border-line bg-surface">
      <div className="flex items-center gap-3 border-b border-line-subtle px-5 py-4">
        <CalendarOff size={18} className="shrink-0 text-content-brand" aria-hidden />
        <div className="min-w-0 flex-1">
          <h2 className="text-base leading-6 font-semibold">Exceptions</h2>
          <p className="text-xs leading-4 text-content-tertiary">
            Specific dates and times your branches are closed. A date is removed once it has passed.
          </p>
        </div>
        <Button variant="secondary" size="sm" onClick={() => setEditing('new')}>
          <Plus size={16} aria-hidden />
          Add exception
        </Button>
      </div>

      {problem && (
        <div className="p-5">
          <AlertBanner
            title="Couldn’t load exceptions"
            description={problem}
            action="Try again"
            onAction={() => setVersion((v) => v + 1)}
          />
        </div>
      )}

      {!problem && closures === null && <p className="px-5 py-6 text-sm text-content-secondary">Loading…</p>}

      {!problem && closures?.length === 0 && (
        <p className="px-5 py-6 text-sm text-content-secondary">No upcoming exceptions.</p>
      )}

      {!problem && closures && closures.length > 0 && (
        <table className="w-full table-fixed text-left">
          <thead className="bg-canvas text-xs font-semibold text-content-secondary">
            <tr className="h-10">
              <th className="w-72 px-5">Date</th>
              <th className="w-[360px]">Closed</th>
              <th>Remarks</th>
              <th className="w-28 pr-5">
                <span className="sr-only">Actions</span>
              </th>
            </tr>
          </thead>
          <tbody className="text-sm">
            {closures.map((closure) => (
              <tr key={closure.id} className="h-14 border-t border-line-subtle align-middle">
                <td className="px-5 py-3 font-medium">{dateLabel(closure.date)}</td>
                <td className="py-3 pr-4">{closedLabel(closure)}</td>
                <td className="py-3 pr-4 break-words text-content-secondary">{closure.remarks || '—'}</td>
                <td className="pr-5">
                  <div className="flex justify-end gap-1">
                    <IconButton
                      icon={Pencil}
                      label={`Edit ${dateLabel(closure.date)}`}
                      size="sm"
                      onClick={() => setEditing(closure)}
                    />
                    <IconButton
                      icon={Trash2}
                      label={`Delete ${dateLabel(closure.date)}`}
                      size="sm"
                      onClick={() => setDeleting(closure)}
                    />
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}

      {editing && (
        <ExceptionDialog
          closure={editing === 'new' ? undefined : editing}
          onClose={() => setEditing(null)}
          onSaved={() => {
            setEditing(null)
            setVersion((v) => v + 1)
          }}
        />
      )}

      {deleting && (
        <DeleteExceptionDialog
          closure={deleting}
          label={dateLabel(deleting.date)}
          onClose={() => setDeleting(null)}
          onDeleted={() => {
            setDeleting(null)
            setVersion((v) => v + 1)
          }}
        />
      )}
    </section>
  )
}
