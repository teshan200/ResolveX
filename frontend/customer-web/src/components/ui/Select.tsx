import { useId } from 'react'
import type { ComponentProps } from 'react'
import { ChevronDownIcon } from '../icons'
import { cn } from './cn'

interface SelectProps extends Omit<ComponentProps<'select'>, 'onChange' | 'value'> {
  /** Accessible name. Hidden visually when the question text above already says it. */
  label: string
  hideLabel?: boolean
  value: string
  options: readonly string[]
  placeholder?: string
  onChange: (value: string) => void
  error?: string
}

// Native select: on phones it opens the device's own picker, which is the easiest control to use.
export function Select({
  label,
  hideLabel = false,
  value,
  options,
  placeholder = 'Select an option',
  onChange,
  error,
  className,
  id,
  ...props
}: SelectProps) {
  const generatedId = useId()
  const selectId = id ?? generatedId

  return (
    <div className="flex flex-col gap-1.5">
      <label
        htmlFor={selectId}
        className={hideLabel ? 'sr-only' : 'text-[13px]/[18px] font-medium text-content'}
      >
        {label}
      </label>
      <div className="relative">
        <select
          id={selectId}
          value={value}
          aria-invalid={Boolean(error)}
          onChange={(event) => onChange(event.target.value)}
          className={cn(
            'h-11 w-full cursor-pointer appearance-none rounded-md bg-surface pr-10 pl-3 text-sm/5 pointer-coarse:text-base/6',
            value ? 'text-content' : 'text-content-tertiary',
            error
              ? 'border-[1.5px] border-danger-fg shadow-[0_0_0_3px_rgba(220,38,38,0.25)] outline-none'
              : 'border border-line focus:border-line-focus focus:outline-2 focus:outline-line-focus/30',
            className,
          )}
          {...props}
        >
          <option value="">{placeholder}</option>
          {options.map((option) => (
            <option key={option} value={option}>
              {option}
            </option>
          ))}
        </select>
        <ChevronDownIcon
          aria-hidden
          className="pointer-events-none absolute top-1/2 right-3 size-[18px] -translate-y-1/2 text-content-secondary"
        />
      </div>
    </div>
  )
}
