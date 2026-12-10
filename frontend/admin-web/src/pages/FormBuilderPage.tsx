import { useCallback, useEffect, useRef, useState } from 'react'
import { ChevronDown, Copy, Eye, GitBranch, GripVertical, History, Plus, Send, Star, Trash2, X } from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import { AlertBanner, Button, Input, Toggle } from '../components/ui'
import { cn } from '../components/ui/cn'
import { choiceTypes, paletteTypes, questionTypes } from '../features/tenant-admin/builder'
import type { Question, QuestionType } from '../features/tenant-admin/builder'
import { useBreadcrumb } from '../layout/breadcrumb'
import { ApiError } from '../services/api'
import { createForm, getForm, publishForm, saveDraft, updatedLabel } from '../services/feedbackFormService'
import type { FormContent, FormDetail } from '../services/feedbackFormService'

/** Wait this long after the last change before autosaving. */
const AUTOSAVE_DELAY_MS = 800
/** How often "autosaved 2 min ago" is brought up to date. */
const CLOCK_TICK_MS = 30_000

/** Question ids only need to be unique within the form; a short random part keeps them unique after a reload. */
const questionId = () => `q-${crypto.randomUUID().slice(0, 8)}`

const newQuestion = (type: QuestionType): Question => ({
  id: questionId(),
  type,
  text: questionTypes[type].text,
  required: false,
  // A section break only splits the form; it is never answered, so it never feeds the AI hint.
  aiHint: type !== 'section',
  options: [...questionTypes[type].options],
})

const selectTrigger =
  'flex h-10 w-full items-center gap-2 overflow-hidden rounded-md border border-line bg-surface px-3 text-sm leading-5 text-content-tertiary'

function Tag({ type }: { type: QuestionType }) {
  const { label, icon: Icon } = questionTypes[type]
  return (
    <span className="flex h-5.5 shrink-0 items-center gap-1 rounded-xs bg-brand-subtle px-2 text-xs leading-4 font-medium whitespace-nowrap text-content-brand">
      <Icon size={12} aria-hidden />
      {label}
    </span>
  )
}

function AnswerPreview({ q }: { q: Question }) {
  switch (q.type) {
    case 'rating':
      return (
        <div className="flex gap-1">
          {[0, 1, 2, 3, 4].map((n) => (
            <span key={n} className="flex size-10 items-center justify-center">
              <Star size={32} aria-hidden className={n === 0 ? 'fill-warning-solid text-warning-solid' : 'text-content-tertiary'} />
            </span>
          ))}
        </div>
      )
    case 'text':
      return (
        <div className="flex flex-col gap-1.5">
          <div className="h-[120px] rounded-md border border-line bg-surface px-3 py-2 text-sm leading-5 text-content-tertiary">
            Please describe your experience in detail…
          </div>
          <p className="text-xs leading-4 text-content-tertiary">Visible to branch staff only</p>
        </div>
      )
    case 'choice':
      return (
        <div className="flex flex-col gap-2">
          {q.options.map((o, i) => (
            <div key={`${o}-${i}`} className="flex items-center gap-2 text-sm leading-5">
              <span className="size-[18px] shrink-0 rounded-full border-[1.5px] border-line-strong bg-surface" />
              {o}
            </div>
          ))}
        </div>
      )
    case 'dropdown':
      return (
        <div className={selectTrigger}>
          <span className="min-w-0 flex-1 truncate">Select an option</span>
          <ChevronDown size={18} className="shrink-0" aria-hidden />
        </div>
      )
    case 'tiles':
      return (
        <div className={selectTrigger}>
          <span className="min-w-0 flex-1 truncate">{q.options.join(' · ')}</span>
          <ChevronDown size={18} className="shrink-0" aria-hidden />
        </div>
      )
    case 'photo':
      return (
        <div className="flex h-20 items-center justify-center rounded-md border border-dashed border-line-strong text-[13px] leading-4.5 text-content-secondary">
          Photo upload
        </div>
      )
    case 'contact':
      return (
        <div className="flex flex-col gap-2">
          <div className={selectTrigger}>Name</div>
          <div className={selectTrigger}>Phone or email</div>
        </div>
      )
    default:
      return <div className="h-px w-full bg-line" />
  }
}

interface Problem {
  title: string
  description: string
}

/** "questions[2].options" becomes "Question 3", "name" becomes "Form name". */
function fieldLabel(field: string): string | null {
  if (field === 'name') return 'Form name'
  const match = /^questions\[(\d+)\]/.exec(field)
  return match ? `Question ${Number(match[1]) + 1}` : null
}

/** A failed save or publish as the banner shows it, with one line per field the server rejected. */
function problemFrom(error: unknown): Problem {
  if (error instanceof ApiError && Object.keys(error.fieldErrors).length > 0) {
    const lines = Object.entries(error.fieldErrors).map(([field, message]) => {
      const label = fieldLabel(field)
      return label ? `${label}: ${message}` : message
    })
    return { title: error.message, description: lines.join(' · ') }
  }
  return { title: 'The form was not saved', description: (error as Error).message }
}

/** "autosaved just now", "autosaved 2 min ago". */
function autosavedText(iso: string) {
  const label = updatedLabel(iso)
  return `autosaved ${/^(Just now|Yesterday)$/.test(label) ? label.toLowerCase() : label}`
}

const contentOf = (detail: FormDetail): FormContent => {
  const editing = detail.draft ?? detail.live
  return { name: editing?.name ?? 'Untitled form', questions: editing?.questions ?? [] }
}

/**
 * Tenant admin feedback form builder (Figma node 42:4608). It edits the form's draft; when only a live version
 * exists, the first change opens the next draft. Changes autosave; Publish makes the draft live.
 */
function FormBuilder({ initial }: { initial: FormDetail }) {
  const navigate = useNavigate()
  const formId = initial.id

  const [detail, setDetail] = useState(initial)
  const [name, setName] = useState(() => contentOf(initial).name)
  const [questions, setQuestions] = useState<Question[]>(() => contentOf(initial).questions)
  const [selectedId, setSelectedId] = useState<string | null>(null)
  const [view, setView] = useState<'Mobile' | 'Desktop'>('Mobile')
  const [dragFrom, setDragFrom] = useState<number | null>(null)
  const [dragType, setDragType] = useState<QuestionType | null>(null)

  // What the server holds, so only real changes are sent.
  const [savedJson, setSavedJson] = useState(() => JSON.stringify(contentOf(initial)))
  const savedRef = useRef(savedJson)
  const latest = useRef<FormContent>(contentOf(initial))
  const inFlight = useRef<Promise<boolean> | null>(null)
  const [saving, setSaving] = useState(false)
  const [saveFailed, setSaveFailed] = useState(false)
  const [publishing, setPublishing] = useState(false)
  const [problem, setProblem] = useState<Problem | null>(null)
  const [, setClock] = useState(0)

  useBreadcrumb(['Feedback forms', name || 'Untitled form'])

  const selected = questions.find((q) => q.id === selectedId) ?? null
  const dirty = JSON.stringify({ name, questions }) !== savedJson

  /** Saves the latest content, one request at a time. Resolves to false if the server refused it. */
  const flush = useCallback(async (): Promise<boolean> => {
    for (;;) {
      if (inFlight.current) {
        await inFlight.current
        continue
      }
      const body = latest.current
      const json = JSON.stringify(body)
      if (json === savedRef.current) return true
      setSaving(true)
      const run = saveDraft(formId, body)
        .then((result) => {
          savedRef.current = json
          setSavedJson(json)
          setDetail(result)
          setSaveFailed(false)
          setProblem(null)
          return true
        })
        .catch((error: unknown) => {
          setSaveFailed(true)
          setProblem(problemFrom(error))
          return false
        })
        .finally(() => {
          inFlight.current = null
          setSaving(false)
        })
      inFlight.current = run
      if (!(await run)) return false
    }
  }, [formId])

  // Autosave shortly after the last change.
  useEffect(() => {
    latest.current = { name, questions }
    if (!dirty) return
    const timer = setTimeout(() => void flush(), AUTOSAVE_DELAY_MS)
    return () => clearTimeout(timer)
  }, [name, questions, dirty, flush])

  // Leaving the builder saves what was typed in the last moment.
  useEffect(() => () => void flush(), [flush])

  useEffect(() => {
    const timer = setInterval(() => setClock((n) => n + 1), CLOCK_TICK_MS)
    return () => clearInterval(timer)
  }, [])

  const version = `v${detail.draft?.number ?? (detail.live ? detail.live.number + 1 : 1)}`
  const hasDraft = detail.draft !== null || dirty

  const subtitle = [
    hasDraft && `Draft ${version}`,
    hasDraft &&
      (saveFailed ? 'not saved' : saving || dirty || !detail.draft ? 'saving…' : autosavedText(detail.draft.updatedAt)),
    detail.live && `v${detail.live.number} is live`,
    !detail.active && 'form is inactive',
  ]
    .filter(Boolean)
    .join(' · ')

  const publish = async () => {
    setPublishing(true)
    try {
      if (!(await flush())) return
      await publishForm(formId)
      navigate('/tenant/feedback-forms')
    } catch (error) {
      setProblem(problemFrom(error))
    } finally {
      setPublishing(false)
    }
  }

  const update = (id: string, patch: Partial<Question>) =>
    setQuestions((qs) => qs.map((q) => (q.id === id ? { ...q, ...patch } : q)))

  const add = (type: QuestionType, at?: number) => {
    const q = newQuestion(type)
    setQuestions((qs) => (at === undefined ? [...qs, q] : [...qs.slice(0, at), q, ...qs.slice(at)]))
    setSelectedId(q.id)
  }

  const duplicate = (q: Question) => {
    const copy = { ...q, id: questionId(), options: [...q.options] }
    setQuestions((qs) => {
      const i = qs.findIndex((x) => x.id === q.id)
      return [...qs.slice(0, i + 1), copy, ...qs.slice(i + 1)]
    })
    setSelectedId(copy.id)
  }

  const remove = (id: string) => {
    setQuestions((qs) => qs.filter((q) => q.id !== id))
    if (selectedId === id) setSelectedId(null)
  }

  const drop = (to: number) => {
    if (dragFrom !== null) {
      setQuestions((qs) => {
        const list = [...qs]
        const [moved] = list.splice(dragFrom, 1)
        list.splice(to > dragFrom ? to - 1 : to, 0, moved)
        return list
      })
    } else if (dragType) {
      add(dragType, to)
    }
    setDragFrom(null)
    setDragType(null)
  }

  const setOption = (i: number, value: string) =>
    selected && update(selected.id, { options: selected.options.map((o, n) => (n === i ? value : o)) })

  return (
    <div className="flex flex-col gap-6">
      <header className="flex items-center gap-4">
        <div className="flex min-w-0 flex-1 flex-col gap-1">
          <input
            aria-label="Form name"
            value={name}
            onChange={(e) => setName(e.target.value)}
            className="w-full bg-transparent text-2xl leading-8 font-semibold tracking-[-0.12px] outline-none"
          />
          <p className="text-sm leading-5 text-content-secondary" aria-live="polite">
            {subtitle}
          </p>
        </div>
        <div className="flex items-start gap-3">
          <Button variant="ghost" className="font-semibold! text-content-secondary!">
            <History size={18} aria-hidden />
            Version history
          </Button>
          <Button variant="outline" className="font-semibold!">
            <Eye size={18} aria-hidden />
            Preview
          </Button>
          <Button className="font-semibold!" onClick={() => void publish()} disabled={!hasDraft || publishing}>
            <Send size={18} aria-hidden />
            Publish {version}
          </Button>
        </div>
      </header>

      {problem && (
        <AlertBanner
          title={problem.title}
          description={problem.description}
          action="Dismiss"
          onAction={() => setProblem(null)}
        />
      )}

      <div className="flex items-start gap-5">
        <aside aria-label="Add question" className="flex w-[232px] shrink-0 flex-col gap-2 rounded-xl border border-line bg-surface px-3 py-4">
          <p className="text-[11px] leading-4 font-semibold tracking-[0.66px] text-content-tertiary uppercase">Add question</p>
          {paletteTypes.map(({ type, label }) => {
            const Icon = questionTypes[type].icon
            return (
              <button
                key={type}
                type="button"
                draggable
                onDragStart={() => setDragType(type)}
                onDragEnd={() => setDragType(null)}
                onClick={() => add(type)}
                className="flex w-full cursor-pointer items-center gap-2 rounded-md border border-line-subtle bg-surface px-3 py-2 text-left hover:bg-canvas"
              >
                <GripVertical size={14} className="shrink-0 text-content-tertiary" aria-hidden />
                <span className="flex size-7 shrink-0 items-center justify-center rounded-sm bg-brand-subtle text-content-brand">
                  <Icon size={14} aria-hidden />
                </span>
                <span className="text-[13px] leading-4.5 font-medium whitespace-nowrap">{label}</span>
              </button>
            )
          })}
        </aside>

        <div className="flex min-w-0 flex-1 flex-col gap-3">
          <div className="flex h-[100px] items-center gap-3">
            <div className="min-w-0 flex-1" />
            <div role="group" aria-label="Preview size" className="flex gap-1 rounded-md bg-muted p-1">
              {(['Mobile', 'Desktop'] as const).map((v) => (
                <button
                  key={v}
                  type="button"
                  aria-pressed={view === v}
                  onClick={() => setView(v)}
                  className={cn(
                    'flex cursor-pointer items-center justify-center rounded-md px-4 py-2 text-[13px] leading-4.5 font-medium whitespace-nowrap',
                    view === v
                      ? 'bg-surface text-content shadow-[0_1px_1px_rgba(11,19,18,0.04),0_1px_1.5px_rgba(11,19,18,0.08)]'
                      : 'text-content-secondary',
                  )}
                >
                  {v}
                </button>
              ))}
            </div>
          </div>

          {questions.map((q, i) => (
            <div
              key={q.id}
              onDragOver={(e) => e.preventDefault()}
              onDrop={() => drop(i)}
              onClick={() => setSelectedId(q.id)}
              className={cn(
                'flex cursor-pointer items-start gap-3 rounded-lg bg-surface p-4',
                q.id === selectedId ? 'border-[1.5px] border-line-brand' : 'border border-line',
              )}
            >
              <span
                draggable
                onDragStart={() => setDragFrom(i)}
                onDragEnd={() => setDragFrom(null)}
                aria-label="Drag to reorder"
                className="shrink-0 cursor-grab text-content-tertiary"
              >
                <GripVertical size={18} aria-hidden />
              </span>
              <div className="flex min-w-0 flex-1 flex-col gap-3">
                <div className="flex items-center gap-2">
                  <Tag type={q.type} />
                  {q.required && <span className="text-xs leading-4 font-semibold text-danger-fg">Required</span>}
                </div>
                <p className="text-base leading-6 font-medium">{q.text}</p>
                <AnswerPreview q={q} />
              </div>
              {q.id === selectedId && (
                <div className="flex shrink-0 flex-col gap-1">
                  {[
                    { icon: Copy, label: 'Duplicate question', onClick: () => duplicate(q) },
                    { icon: GitBranch, label: 'Add condition', onClick: undefined },
                    { icon: Trash2, label: 'Delete question', onClick: () => remove(q.id) },
                  ].map(({ icon: Icon, label, onClick }) => (
                    <button
                      key={label}
                      type="button"
                      aria-label={label}
                      title={label}
                      onClick={(e) => {
                        e.stopPropagation()
                        onClick?.()
                      }}
                      className="flex size-8 cursor-pointer items-center justify-center rounded-md text-content-tertiary hover:bg-muted"
                    >
                      <Icon size={16} aria-hidden />
                    </button>
                  ))}
                </div>
              )}
            </div>
          ))}

          <button
            type="button"
            onClick={() => add('rating')}
            onDragOver={(e) => e.preventDefault()}
            onDrop={() => drop(questions.length)}
            className="flex w-full cursor-pointer items-center justify-center gap-2 rounded-lg border border-dashed border-line-strong p-4 text-[13px] leading-4.5 font-medium whitespace-nowrap text-content-secondary hover:bg-surface"
          >
            <Plus size={16} aria-hidden />
            Drag a question here or click to add
          </button>
        </div>

        <aside aria-label="Question settings" className="flex w-[300px] shrink-0 flex-col gap-4 rounded-xl border border-line bg-surface p-4">
          <div className="flex items-center justify-between">
            <h2 className="text-base leading-6 font-semibold whitespace-nowrap">Question settings</h2>
            {selected && <Tag type={selected.type} />}
          </div>
          {selected ? (
            <>
              <Input label="Question" value={selected.text} onChange={(e) => update(selected.id, { text: e.target.value })} />
              {choiceTypes.includes(selected.type) && (
                <div className="flex flex-col gap-2">
                  <p className="text-[13px] leading-4.5 font-medium">Options</p>
                  {selected.options.map((o, i) => (
                    <div key={i} className="flex items-center gap-2 rounded-md border border-line p-2">
                      <GripVertical size={14} className="shrink-0 text-content-tertiary" aria-hidden />
                      <input
                        aria-label={`Option ${i + 1}`}
                        value={o}
                        onChange={(e) => setOption(i, e.target.value)}
                        className="min-w-0 flex-1 bg-transparent text-[13px] leading-4.5 outline-none"
                      />
                      <button
                        type="button"
                        aria-label={`Remove option ${i + 1}`}
                        onClick={() => update(selected.id, { options: selected.options.filter((_, n) => n !== i) })}
                        className="shrink-0 cursor-pointer text-content-tertiary hover:text-content"
                      >
                        <X size={14} aria-hidden />
                      </button>
                    </div>
                  ))}
                  <button
                    type="button"
                    onClick={() => update(selected.id, { options: [...selected.options, `Option ${selected.options.length + 1}`] })}
                    className="w-fit cursor-pointer text-[13px] leading-4.5 font-semibold text-content-link"
                  >
                    + Add option
                  </button>
                </div>
              )}
              {selected.type !== 'section' && (
                <>
                  <Toggle checked={selected.required} onChange={(required) => update(selected.id, { required })} label="Required" />
                  <Toggle checked={selected.aiHint} onChange={(aiHint) => update(selected.id, { aiHint })} label="Feeds AI category hint" />
                </>
              )}
            </>
          ) : (
            <p className="text-[13px] leading-4.5 text-content-secondary">Select a question to edit its settings.</p>
          )}
        </aside>
      </div>
    </div>
  )
}

function StatusLine({ text, alert = false }: { text: string; alert?: boolean }) {
  return (
    <p role={alert ? 'alert' : undefined} className="py-10 text-center text-sm leading-5 text-content-secondary">
      {text}
    </p>
  )
}

/** "New form": creates the form (Draft v1, "Untitled form") and opens it, so every change from then on autosaves. */
function NewForm() {
  const navigate = useNavigate()
  const started = useRef(false)
  const [problem, setProblem] = useState<string | null>(null)

  useEffect(() => {
    // Development mode runs effects twice; one form is enough.
    if (started.current) return
    started.current = true
    createForm()
      .then((form) => navigate(`/tenant/feedback-forms/${form.id}`, { replace: true }))
      .catch((error: Error) => setProblem(error.message))
  }, [navigate])

  return <StatusLine text={problem ?? 'Creating form…'} alert={problem !== null} />
}

function ExistingForm({ formId }: { formId: string }) {
  const [detail, setDetail] = useState<FormDetail | null>(null)
  const [problem, setProblem] = useState<string | null>(null)

  useEffect(() => {
    let current = true
    getForm(formId)
      .then((result) => current && setDetail(result))
      .catch((error: Error) => current && setProblem(error.message))
    return () => {
      current = false
    }
  }, [formId])

  if (detail) return <FormBuilder initial={detail} />
  return <StatusLine text={problem ?? 'Loading form…'} alert={problem !== null} />
}

export function FormBuilderPage() {
  const { formId = 'new' } = useParams()
  if (formId === 'new') return <NewForm />
  // Keyed so that moving to another form starts from that form's own questions.
  return <ExistingForm key={formId} formId={formId} />
}
