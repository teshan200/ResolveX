import { loadSession } from '../auth/nativeAuth'

// Calls to the backend (tenant-service, org-service). Every error comes back in the same shape
// { status, message, errors } where `errors` maps field names to messages (see backend/README.md).

export const API_BASE_URL = import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8081'

export class ApiError extends Error {
  readonly status: number
  readonly fieldErrors: Record<string, string>

  constructor(status: number, message: string, fieldErrors: Record<string, string> = {}) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.fieldErrors = fieldErrors
  }
}

const NETWORK_ERROR = 'We couldn’t reach the server. Check your connection and try again.'

async function readBody(response: Response): Promise<unknown> {
  const text = await response.text()
  if (!text) return undefined
  try {
    return JSON.parse(text)
  } catch {
    return undefined
  }
}

// Authenticated read: the backend validates the token and decides who the caller is.
export async function getJson<T>(path: string, accessToken: string): Promise<T> {
  let response: Response
  try {
    response = await fetch(`${API_BASE_URL}${path}`, {
      headers: { Authorization: `Bearer ${accessToken}` },
    })
  } catch {
    throw new ApiError(0, NETWORK_ERROR)
  }

  const data = await readBody(response)
  if (response.ok) return data as T

  const error = (data ?? {}) as { message?: string; errors?: Record<string, string> }
  throw new ApiError(
    response.status,
    error.message ?? 'Something went wrong. Please try again.',
    error.errors ?? {},
  )
}

export async function postJson<T>(path: string, body: unknown): Promise<T> {
  let response: Response
  try {
    response = await fetch(`${API_BASE_URL}${path}`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    })
  } catch {
    throw new ApiError(0, NETWORK_ERROR)
  }

  const data = await readBody(response)
  if (response.ok) return data as T

  const error = (data ?? {}) as { message?: string; errors?: Record<string, string> }
  throw new ApiError(
    response.status,
    error.message ?? 'Something went wrong. Please try again.',
    error.errors ?? {},
  )
}

// Where org-service runs (branches, employees, hierarchy). No gateway exists yet, so the web app calls it directly.
export const ORG_API_URL = import.meta.env.VITE_ORG_API_URL ?? 'http://localhost:8082'

// Signed-in request to another service. The token comes from the saved sign-in; the service checks it and decides
// the tenant and role itself, so nothing about the company is ever sent from here.
export async function authedJson<T>(
  baseUrl: string,
  method: 'GET' | 'POST' | 'PATCH' | 'PUT' | 'DELETE',
  path: string,
  body?: unknown,
): Promise<T> {
  const session = loadSession()
  if (!session) throw new ApiError(401, 'Your session has ended. Please sign in again.')

  let response: Response
  try {
    response = await fetch(`${baseUrl}${path}`, {
      method,
      headers: {
        Authorization: `Bearer ${session.accessToken}`,
        ...(body === undefined ? {} : { 'Content-Type': 'application/json' }),
      },
      body: body === undefined ? undefined : JSON.stringify(body),
    })
  } catch {
    throw new ApiError(0, NETWORK_ERROR)
  }

  const data = await readBody(response)
  if (response.ok) return data as T

  const error = (data ?? {}) as { message?: string; errors?: Record<string, string> }
  throw new ApiError(
    response.status,
    response.status === 401
      ? 'Your session has ended. Please sign in again.'
      : (error.message ?? 'Something went wrong. Please try again.'),
    error.errors ?? {},
  )
}

// Signed-in download of a file (for example a QR code picture). A plain <img src> cannot send the token, so the file
// is fetched here and handed back as a Blob.
export async function authedBlob(baseUrl: string, path: string): Promise<Blob> {
  const session = loadSession()
  if (!session) throw new ApiError(401, 'Your session has ended. Please sign in again.')

  let response: Response
  try {
    response = await fetch(`${baseUrl}${path}`, { headers: { Authorization: `Bearer ${session.accessToken}` } })
  } catch {
    throw new ApiError(0, NETWORK_ERROR)
  }
  if (response.ok) return response.blob()

  const data = (await readBody(response)) as { message?: string } | undefined
  throw new ApiError(
    response.status,
    response.status === 401
      ? 'Your session has ended. Please sign in again.'
      : (data?.message ?? 'Something went wrong. Please try again.'),
  )
}
