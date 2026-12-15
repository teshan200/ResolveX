// Cloudflare Turnstile, the "I am not a robot" check. Only the public site key lives here; the secret key stays on
// feedback-service, which checks each token with Cloudflare. With no site key set, no check is shown (development)
// and feedback-service must have no secret key either.

/** The public site key of the Turnstile widget. Empty when none is set. */
export const TURNSTILE_SITE_KEY: string = (import.meta.env.VITE_TURNSTILE_SITE_KEY ?? '').trim()

interface TurnstileApi {
  render: (
    container: HTMLElement,
    options: {
      sitekey: string
      theme?: 'light' | 'dark' | 'auto'
      callback: (token: string) => void
      'expired-callback': () => void
      'error-callback': () => void
    },
  ) => string
  reset: (widgetId: string) => void
  remove: (widgetId: string) => void
}

declare global {
  interface Window {
    turnstile?: TurnstileApi
  }
}

const SCRIPT_URL = 'https://challenges.cloudflare.com/turnstile/v0/api.js?render=explicit'

let loading: Promise<TurnstileApi> | null = null

/** Loads Cloudflare's script once. Rejects when it cannot be loaded (offline, or blocked by an extension). */
export function loadTurnstile(): Promise<TurnstileApi> {
  if (window.turnstile) return Promise.resolve(window.turnstile)
  if (loading) return loading

  loading = new Promise<TurnstileApi>((resolve, reject) => {
    const script = document.createElement('script')
    script.src = SCRIPT_URL
    script.async = true
    script.onload = () => {
      if (window.turnstile) resolve(window.turnstile)
      else reject(new Error('Turnstile did not start'))
    }
    script.onerror = () => reject(new Error('Turnstile could not be loaded'))
    document.head.appendChild(script)
  }).catch((error: unknown) => {
    // Allow another try (the guest can tap "try again") instead of remembering the failure.
    loading = null
    throw error
  })
  return loading
}
