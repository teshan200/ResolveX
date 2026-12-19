import { AlertCircleIcon } from '../icons'

// Inline error under a question.
export function FieldError({ message, id }: { message: string; id?: string }) {
  return (
    <p id={id} role="alert" className="flex items-center gap-1.5 text-xs/4 font-medium text-danger-fg">
      <AlertCircleIcon className="size-3.5 shrink-0" />
      {message}
    </p>
  )
}
