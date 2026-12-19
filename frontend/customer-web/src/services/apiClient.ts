// Small fetch wrapper for the public (no sign-in) feedback-service endpoints.

// Target architecture: every call goes through the API Gateway (:8080), which routes to the services
// and rate-limits public traffic. Until the gateway exists, calls go straight to feedback-service (:8083).
// Set VITE_API_GATEWAY_URL once the gateway is up and nothing else needs to change.
export const FEEDBACK_API_URL: string =
  import.meta.env.VITE_API_GATEWAY_URL ??
  import.meta.env.VITE_FEEDBACK_API_URL ??
  'http://localhost:8083'

/** Set VITE_FEEDBACK_MOCK=true to use built-in sample data instead of calling feedback-service. */
export const USE_MOCK_API = import.meta.env.VITE_FEEDBACK_MOCK === 'true'

/** An error from the API. `status` is the HTTP status, or 0 when the server could not be reached. */
export class ApiError extends Error {
  readonly status: number
  /** What to fix, by question id (a photo's is "file:<question id>"), or "form" / "captcha" for the whole form. */
  readonly errors: Record<string, string>
  /** Seconds to wait before trying again, from a 429 answer; null when the server did not say. */
  readonly retryAfterSeconds: number | null

  constructor(
    status: number,
    message: string,
    errors: Record<string, string> = {},
    retryAfterSeconds: number | null = null,
  ) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.errors = errors
    this.retryAfterSeconds = retryAfterSeconds
  }
}

const NETWORK_MESSAGE = 'We couldn’t reach the server. Check your connection and try again.'

async function request<T>(path: string, init: RequestInit): Promise<T> {
  let response: Response
  try {
    response = await fetch(`${FEEDBACK_API_URL}${path}`, {
      ...init,
      headers: { Accept: 'application/json', ...init.headers },
    })
  } catch {
    throw new ApiError(0, NETWORK_MESSAGE)
  }

  if (!response.ok) {
    // The backend answers errors as JSON with a message; fall back to a generic one.
    const body = (await response.json().catch(() => null)) as {
      message?: string
      errors?: Record<string, string>
    } | null
    // Only readable from another address when the server lists the header as exposed (it does).
    const wait = Number(response.headers.get('Retry-After'))
    throw new ApiError(
      response.status,
      body?.message ?? 'Something went wrong. Please try again.',
      body?.errors ?? {},
      Number.isFinite(wait) && wait > 0 ? wait : null,
    )
  }

  return (await response.json()) as T
}

export function getJson<T>(path: string): Promise<T> {
  return request<T>(path, {})
}

/** POST a multipart body (the browser sets the boundary, so no Content-Type header here). */
export function postForm<T>(path: string, body: FormData, headers: Record<string, string> = {}): Promise<T> {
  return request<T>(path, { method: 'POST', body, headers })
}
