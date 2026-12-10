import { cn } from './cn'

interface ScaleRatingProps {
  value: number
  onChange: (value: number) => void
  /** Accessible name of the group. */
  label: string
  /** Lowest number on the scale. */
  min?: number
  /** Highest number on the scale. */
  max?: number
  lowLabel: string
  highLabel: string
}

// A row of numbered buttons, for example a 0 to 10 "how likely" question.
export function ScaleRating({
  value,
  onChange,
  label,
  min = 0,
  max = 10,
  lowLabel,
  highLabel,
}: ScaleRatingProps) {
  const points = Array.from({ length: max - min + 1 }, (_, index) => min + index)

  return (
    <div className="flex flex-col gap-2">
      <div role="radiogroup" aria-label={label} className="flex gap-1 max-[359px]:grid max-[359px]:grid-cols-6">
        {points.map((point) => (
          <button
            key={point}
            type="button"
            role="radio"
            aria-checked={value === point}
            onClick={() => onChange(point)}
            className={cn(
              'flex h-9 min-w-0 flex-1 pointer-coarse:h-11 cursor-pointer items-center justify-center rounded-sm text-xs/4 font-semibold transition-colors',
              'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-line-focus',
              value === point
                ? 'bg-brand text-on-brand'
                : 'bg-muted text-content-secondary hover:bg-line',
            )}
          >
            {point}
          </button>
        ))}
      </div>
      <div className="flex items-start justify-between text-xs/4 font-medium text-content-tertiary">
        <span>{lowLabel}</span>
        <span>{highLabel}</span>
      </div>
    </div>
  )
}
