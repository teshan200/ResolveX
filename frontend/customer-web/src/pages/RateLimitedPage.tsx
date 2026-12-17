import { useEffect, useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { ClockIcon, SearchIcon, TimerIcon } from '../components/icons'
import { Button } from '../components/ui'

// Used when the server did not say how long to wait. 04:52 matches the design.
const DEFAULT_WAIT_SECONDS = 4 * 60 + 52

function formatWait(total: number) {
  const minutes = String(Math.floor(total / 60)).padStart(2, '0')
  const seconds = String(total % 60).padStart(2, '0')
  return `${minutes}:${seconds}`
}

export function RateLimitedPage() {
  const navigate = useNavigate()
  // The wait the server asked for (Retry-After), passed in by the page that was refused.
  const state = useLocation().state as { waitSeconds?: number | null } | null
  const [remaining, setRemaining] = useState(state?.waitSeconds ?? DEFAULT_WAIT_SECONDS)

  useEffect(() => {
    if (remaining <= 0) return
    const timer = setTimeout(() => setRemaining((value) => value - 1), 1000)
    return () => clearTimeout(timer)
  }, [remaining])

  return (
    <div className="flex flex-col items-center gap-5 px-4 pt-16 pb-4 text-center">
      <span className="flex size-[72px] items-center justify-center rounded-full bg-amber-50">
        <span className="flex size-[52px] items-center justify-center rounded-full bg-amber-100 text-orange-600">
          <TimerIcon className="size-6" />
        </span>
      </span>

      <div className="flex flex-col gap-2">
        <h1 className="text-2xl/8 font-semibold tracking-tight text-content">
          Too many submissions
        </h1>
        <p className="max-w-80 text-sm/5 text-content-secondary">
          For security, a form can only be opened or sent so many times in a short while. Please
          try again in a few minutes.
        </p>
      </div>

      <span
        role="timer"
        className="flex items-center gap-2 rounded-full bg-muted px-4 py-2 font-mono text-sm/5 font-medium text-content"
      >
        <ClockIcon className="size-4 text-content-secondary" />
        {remaining > 0 ? `Try again in ${formatWait(remaining)}` : 'You can try again now'}
      </span>

      <p className="text-xs/4 text-content-tertiary">Error 429 · SEC-01 rate limit</p>

      <Button
        variant="outline"
        size="lg"
        className="w-full text-base"
        onClick={() => navigate('/track')}
      >
        <SearchIcon className="size-5" />
        Track an existing case
      </Button>
    </div>
  )
}
