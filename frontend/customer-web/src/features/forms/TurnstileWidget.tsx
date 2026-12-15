import { useEffect, useRef, useState } from 'react'
import { loadTurnstile } from './turnstile'

interface TurnstileWidgetProps {
  siteKey: string
  /** Called with a fresh one-time token when the check passes, and with null when it expires, fails or is reset. */
  onToken: (token: string | null) => void
  /** Change this number to ask for a new token. A token works only once, so do it after every send attempt. */
  resetKey: number
}

// The Cloudflare check. It usually passes by itself in a moment and shows nothing; only a suspicious visitor sees a
// challenge.
export function TurnstileWidget({ siteKey, onToken, resetKey }: TurnstileWidgetProps) {
  const container = useRef<HTMLDivElement>(null)
  const widgetId = useRef<string | null>(null)
  const onTokenRef = useRef(onToken)
  const [failed, setFailed] = useState(false)
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    onTokenRef.current = onToken
  })

  useEffect(() => {
    let cancelled = false
    let id: string | null = null

    loadTurnstile()
      .then((turnstile) => {
        if (cancelled || !container.current) return
        id = turnstile.render(container.current, {
          sitekey: siteKey,
          theme: 'auto',
          callback: (token) => onTokenRef.current(token),
          'expired-callback': () => onTokenRef.current(null),
          'error-callback': () => {
            onTokenRef.current(null)
            setFailed(true)
          },
        })
        widgetId.current = id
      })
      .catch(() => {
        if (!cancelled) setFailed(true)
      })

    return () => {
      cancelled = true
      if (id) window.turnstile?.remove(id)
      widgetId.current = null
    }
  }, [siteKey, attempt])

  // Ask for a new token when the form says so (after a send attempt).
  const firstRun = useRef(true)
  useEffect(() => {
    if (firstRun.current) {
      firstRun.current = false
      return
    }
    if (widgetId.current) window.turnstile?.reset(widgetId.current)
    onTokenRef.current(null)
  }, [resetKey])

  return (
    <div className="flex flex-col items-center gap-2">
      <div ref={container} />
      {failed && (
        <p role="alert" className="text-center text-sm/5 text-content-secondary">
          The security check could not load.{' '}
          <button
            type="button"
            className="cursor-pointer font-medium text-content-brand underline"
            onClick={() => {
              setFailed(false)
              setAttempt((value) => value + 1)
            }}
          >
            Try again
          </button>
        </p>
      )}
    </div>
  )
}
