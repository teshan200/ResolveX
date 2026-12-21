import { useId } from 'react'
import type { ComponentProps } from 'react'
import { cn } from './cn'

interface TextareaProps extends ComponentProps<'textarea'> {
  label?: string
  helper?: string
  error?: string
}

export function Textarea({ label, helper, error, className, id, ...props }: TextareaProps) {
  const generatedId = useId()
  const textareaId = id ?? generatedId

  return (
    <div className="flex flex-col gap-1.5">
      {label && (
        <label htmlFor={textareaId} className="text-[13px] leading-4.5 font-medium text-content">
          {label}
        </label>
      )}
      <textarea
        id={textareaId}
        aria-invalid={Boolean(error)}
        className={cn(
          'min-h-28 resize-y rounded-md border bg-surface px-3 py-2.5 text-sm leading-5 text-content outline-none',
          'placeholder:text-content-tertiary',
          error
            ? 'border-danger-fg shadow-[inset_0_0_0_0.5px_var(--color-danger-fg),0_0_0_3px_rgba(220,38,38,0.25)]'
            : 'border-line focus:border-line-focus focus:shadow-[inset_0_0_0_0.5px_var(--color-line-focus),0_0_0_3px_rgba(42,140,126,0.35)]',
          className,
        )}
        {...props}
      />
      {(error || helper) && (
        <p className={cn('text-xs', error ? 'text-danger-fg' : 'text-content-tertiary')}>{error ?? helper}</p>
      )}
    </div>
  )
}
