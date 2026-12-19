import type { ReactNode } from 'react'
import { cn } from '../../components/ui/cn'

// A grey block that pulses. Stops pulsing for people who asked for reduced motion.
function Bone({ className, round = 'rounded-md' }: { className?: string; round?: string }) {
  return (
    <span
      aria-hidden
      className={cn('block animate-pulse bg-muted motion-reduce:animate-none', round, className)}
    />
  )
}

function CardBones({ children }: { children: ReactNode }) {
  return (
    <div className="flex flex-col gap-3 rounded-xl border border-line-subtle bg-surface p-4">
      {children}
    </div>
  )
}

// Shown while the form is fetched. It has the shape of the real form (cards with a title, then stars,
// tiles or a text box) so the page does not jump when the questions arrive.
export function FormSkeleton() {
  return (
    <div role="status" aria-busy="true" className="flex flex-1 flex-col">
      <span className="sr-only">Loading the feedback form…</span>

      <div className="flex flex-col gap-3 p-4">
        <CardBones>
          <Bone className="h-5 w-3/4" />
          <div className="flex justify-between">
            {Array.from({ length: 5 }, (_, index) => (
              <Bone key={index} round="rounded-full" className="size-10" />
            ))}
          </div>
        </CardBones>

        <CardBones>
          <Bone className="h-5 w-1/2" />
          <div className="grid grid-cols-2 gap-2 sm:grid-cols-3">
            {Array.from({ length: 4 }, (_, index) => (
              <Bone key={index} round="rounded-lg" className="h-14" />
            ))}
          </div>
        </CardBones>

        <CardBones>
          <Bone className="h-5 w-2/3" />
          <Bone className="h-[112px]" />
        </CardBones>
      </div>

      {/* The submit bar is where the real one will be. */}
      <div className="sticky bottom-0 mt-auto border-t border-line-subtle bg-surface p-4 pb-[max(1rem,env(safe-area-inset-bottom))]">
        <Bone className="h-12 w-full" />
      </div>
    </div>
  )
}
