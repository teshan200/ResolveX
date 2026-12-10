import { useEffect, useState } from 'react'
import { CircleCheck, CircleDot, History } from 'lucide-react'
import { Button, Drawer, Modal, StatusPill } from '../../components/ui'
import { cn } from '../../components/ui/cn'
import { getVersions, updatedLabel } from '../../services/feedbackFormService'
import type { FormContent, FormVersion } from '../../services/feedbackFormService'
import { AnswerPreview } from './AnswerPreview'

type View = 'Mobile' | 'Desktop'

/** The form as a customer would see it. Closed while {@code content} is null. */
export function FormPreview({
  content,
  title,
  view,
  onViewChange,
  onClose,
}: {
  content: FormContent | null
  title: string
  view: View
  onViewChange: (view: View) => void
  onClose: () => void
}) {
  return (
    <Modal open={content !== null} title={title} onClose={onClose} size="lg" topClass="pt-10">
      <div role="group" aria-label="Preview size" className="flex gap-1 self-center rounded-md bg-muted p-1">
        {(['Mobile', 'Desktop'] as const).map((v) => (
          <button
            key={v}
            type="button"
            aria-pressed={view === v}
            onClick={() => onViewChange(v)}
            className={cn(
              'cursor-pointer rounded-md px-4 py-2 text-[13px] leading-4.5 font-medium',
              view === v ? 'bg-surface text-content' : 'text-content-secondary',
            )}
          >
            {v}
          </button>
        ))}
      </div>
      <div
        className={cn(
          'mb-4 flex w-full flex-col gap-5 self-center rounded-lg border border-line p-4',
          view === 'Mobile' && 'max-w-90',
        )}
      >
        <h3 className="text-xl leading-7 font-semibold">{content?.name}</h3>
        {content?.questions.length === 0 && (
          <p className="text-[13px] leading-4.5 text-content-secondary">This form has no questions yet.</p>
        )}
        {content?.questions.map((q) =>
          q.type === 'section' ? (
            <div key={q.id} className="flex flex-col gap-2">
              <AnswerPreview q={q} />
              <h4 className="text-base leading-6 font-semibold">{q.text}</h4>
            </div>
          ) : (
            <div key={q.id} className="flex flex-col gap-2">
              <p className="text-base leading-6 font-medium">
                {q.text}
                {q.required && <span className="text-danger-fg"> *</span>}
              </p>
              <AnswerPreview q={q} />
            </div>
          ),
        )}
      </div>
    </Modal>
  )
}

const statePill = {
  Draft: { tone: 'new', icon: CircleDot },
  Published: { tone: 'resolved', icon: CircleCheck },
  Retired: { tone: 'neutral', icon: History },
} as const

const date = (iso: string) =>
  new Date(iso).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' })

function VersionList({ formId, onPreview }: { formId: string; onPreview: (version: FormVersion) => void }) {
  const [versions, setVersions] = useState<FormVersion[] | null>(null)
  const [problem, setProblem] = useState<string | null>(null)

  useEffect(() => {
    let current = true
    getVersions(formId)
      .then((result) => current && setVersions(result))
      .catch((error: Error) => current && setProblem(error.message))
    return () => {
      current = false
    }
  }, [formId])

  if (!versions) {
    return (
      <p role={problem ? 'alert' : undefined} className="text-sm leading-5 text-content-secondary">
        {problem ?? 'Loading versions…'}
      </p>
    )
  }

  return (
    <ul className="flex flex-col gap-3">
      {versions.map((version) => {
        const pill = statePill[version.state]
        const questions = version.questions.length
        return (
          <li key={version.id} className="flex items-center gap-3 rounded-lg border border-line p-4">
            <div className="flex min-w-0 flex-1 flex-col gap-1">
              <div className="flex items-center gap-2">
                <span className="font-mono text-[13px] leading-5 font-medium">v{version.number}</span>
                <StatusPill tone={pill.tone} icon={pill.icon}>
                  {version.state}
                </StatusPill>
              </div>
              <p className="truncate text-sm leading-5 font-medium">{version.name}</p>
              <p className="text-xs leading-4 text-content-tertiary">
                {questions} {questions === 1 ? 'question' : 'questions'} ·{' '}
                {version.publishedAt
                  ? `Published ${date(version.publishedAt)}`
                  : `Updated ${updatedLabel(version.updatedAt)}`}
              </p>
            </div>
            <Button variant="outline" className="font-semibold!" onClick={() => onPreview(version)}>
              Preview
            </Button>
          </li>
        )
      })}
    </ul>
  )
}

/** Every version of the form, newest first. Read only: a published version never changes. */
export function VersionHistory({
  formId,
  open,
  onClose,
  onPreview,
}: {
  formId: string
  open: boolean
  onClose: () => void
  onPreview: (version: FormVersion) => void
}) {
  return (
    <Drawer open={open} title="Version history" description="Published versions never change." onClose={onClose}>
      {/* Mounted only while open, so the list is read again each time. */}
      <VersionList formId={formId} onPreview={onPreview} />
    </Drawer>
  )
}
