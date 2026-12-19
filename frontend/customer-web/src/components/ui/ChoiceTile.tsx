import type { ReactNode } from 'react'
import { cn } from './cn'

interface ChoiceTileProps {
  label: string
  icon: ReactNode
  selected: boolean
  onToggle: () => void
  /** "checkbox" for multi-select questions, "radio" when only one tile can be chosen. */
  role?: 'checkbox' | 'radio'
}

// Large tap target for a choice, used for the "which area" and "fully resolved" questions.
export function ChoiceTile({ label, icon, selected, onToggle, role = 'checkbox' }: ChoiceTileProps) {
  return (
    <button
      type="button"
      role={role}
      aria-checked={selected}
      onClick={onToggle}
      className={cn(
        'flex h-14 cursor-pointer items-center gap-3 rounded-lg px-3 text-left text-sm/5 font-semibold text-content transition-colors',
        'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-line-focus',
        selected
          ? 'border-[1.5px] border-line-brand bg-brand-muted'
          : 'border border-line bg-surface hover:bg-muted',
      )}
    >
      <span
        className={cn(
          'flex size-8 shrink-0 items-center justify-center rounded-full [&>svg]:size-4',
          selected ? 'bg-brand text-on-brand' : 'bg-brand-subtle text-content-brand',
        )}
      >
        {icon}
      </span>
      <span className="min-w-0 flex-1">{label}</span>
    </button>
  )
}
