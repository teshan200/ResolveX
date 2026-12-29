import { ChevronDown, Star } from 'lucide-react'
import type { Question } from './builder'

const selectTrigger =
  'flex h-10 w-full items-center gap-2 overflow-hidden rounded-md border border-line bg-surface px-3 text-sm leading-5 text-content-tertiary'

/** What the customer sees under a question. Display only: nothing can be filled in. */
export function AnswerPreview({ q }: { q: Question }) {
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
    case 'feedback':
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
