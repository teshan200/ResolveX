import { ChevronDown, ChevronUp, Clock } from 'lucide-react'
import type { KeyboardEvent } from 'react'
import { useController } from 'react-hook-form'
import type { Control } from 'react-hook-form'
import { Select } from '../../../components/ui'
import { cn } from '../../../components/ui/cn'
import { durationUnits, stepAmount } from './duration'
import type { DurationUnit } from './duration'
import type { SlaPoliciesFormValues } from './schema'

interface DurationFieldProps {
  control: Control<SlaPoliciesFormValues>
  name: `policies.${number}.${'acknowledge' | 'resolve'}`
  /** Names the inputs for screen readers, e.g. "High resolve within". */
  label: string
}

const stepButton =
  'flex h-4 w-5 cursor-pointer items-center justify-center rounded-sm text-content-secondary hover:bg-muted hover:text-content'

/** A time that can be typed or moved up and down, with a minutes / hours selector beside it. */
export function DurationField({ control, name, label }: DurationFieldProps) {
  const { field: amount, fieldState } = useController({ control, name: `${name}.amount` })
  const { field: unit } = useController({ control, name: `${name}.unit` })
  const error = fieldState.error?.message
  const { ref: amountRef } = amount

  const step = (direction: 1 | -1) =>
    amount.onChange(stepAmount({ amount: amount.value, unit: unit.value }, direction))

  const onKeyDown = (event: KeyboardEvent) => {
    if (event.key !== 'ArrowUp' && event.key !== 'ArrowDown') return
    event.preventDefault()
    step(event.key === 'ArrowUp' ? 1 : -1)
  }

  return (
    <div className="flex flex-col gap-1.5">
      <div className="flex gap-2">
        <div
          className={cn(
            'flex h-10 w-[108px] items-center gap-2 rounded-md border bg-surface pr-1 pl-3',
            error
              ? 'border-danger-fg shadow-[inset_0_0_0_0.5px_var(--color-danger-fg),0_0_0_3px_rgba(220,38,38,0.25)]'
              : 'border-line focus-within:border-line-focus focus-within:shadow-[inset_0_0_0_0.5px_var(--color-line-focus),0_0_0_3px_rgba(42,140,126,0.35)]',
          )}
        >
          <Clock size={18} className="shrink-0 text-content" aria-hidden />
          <input
            ref={amountRef}
            name={amount.name}
            value={amount.value ?? ''}
            onChange={amount.onChange}
            onBlur={amount.onBlur}
            onKeyDown={onKeyDown}
            inputMode="numeric"
            autoComplete="off"
            aria-label={label}
            aria-invalid={Boolean(error)}
            className="w-full min-w-0 flex-1 bg-transparent text-sm leading-5 text-content outline-none"
          />
          <div className="flex shrink-0 flex-col">
            <button type="button" tabIndex={-1} aria-label={`Increase ${label}`} className={stepButton} onClick={() => step(1)}>
              <ChevronUp size={14} aria-hidden />
            </button>
            <button type="button" tabIndex={-1} aria-label={`Decrease ${label}`} className={stepButton} onClick={() => step(-1)}>
              <ChevronDown size={14} aria-hidden />
            </button>
          </div>
        </div>
        <div className="w-[108px]">
          <Select
            aria-label={`${label} unit`}
            options={[...durationUnits]}
            name={unit.name}
            value={unit.value ?? durationUnits[0]}
            onChange={(event) => unit.onChange(event.target.value as DurationUnit)}
            onBlur={unit.onBlur}
          />
        </div>
      </div>
      {error && <p className="text-xs whitespace-nowrap text-danger-fg">{error}</p>}
    </div>
  )
}
