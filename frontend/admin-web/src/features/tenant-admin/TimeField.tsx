import { Clock } from 'lucide-react'
import { cn } from '../../components/ui/cn'
import { timeOptions } from './times'

/** The half-hour time picker of the General settings tab. */
export function TimeField({
  label,
  value,
  disabled = false,
  onChange,
  className,
}: {
  label: string
  value: string
  disabled?: boolean
  onChange: (value: string) => void
  className?: string
}) {
  return (
    <label
      className={cn(
        'flex h-10 w-60 items-center gap-2 rounded-md border border-line px-3 focus-within:border-line-focus',
        disabled ? 'cursor-not-allowed bg-muted text-content-disabled' : 'bg-surface text-content',
        className,
      )}
    >
      <select
        aria-label={label}
        value={value}
        disabled={disabled}
        onChange={(e) => onChange(e.target.value)}
        className="min-w-0 flex-1 cursor-pointer appearance-none bg-transparent text-sm leading-5 outline-none disabled:cursor-not-allowed"
      >
        {/* A saved time between the half hours is still shown as it is. */}
        {(timeOptions.includes(value) ? timeOptions : [value, ...timeOptions]).map((t) => (
          <option key={t} value={t}>
            {t}
          </option>
        ))}
      </select>
      <Clock size={16} className="shrink-0" aria-hidden />
    </label>
  )
}
