// Signing in with Asgardeo from our own pages, without the SDK.
//
// Email and password use Asgardeo's app-native authentication API (three requests, all with PKCE):
//   1. POST /oauth2/authorize (response_mode=direct) starts a sign-in "flow" and lists the options.
//   2. POST /oauth2/authn sends the email and password for that flow.
//   3. POST /oauth2/token swaps the returned code for tokens.
// Google needs a page redirect, so it uses the normal authorize URL and the same token swap afterwards.
// The access token is only ever sent to our backend, which validates it and decides the role.

import { authConfig } from './authConfig'

export class AuthError extends Error {
  constructor(message: string) {
    super(message)
    this.name = 'AuthError'
  }
}

export interface Session {
  accessToken: string
  idToken: string | null
  expiresAt: number
  via: 'password' | 'google'
}

const SESSION_KEY = 'resolvex.session'
const PENDING_KEY = 'resolvex.pending-sign-in'

const UNREACHABLE = 'We couldn’t reach the sign-in service. Check your connection and try again.'
const UNSUPPORTED = 'This sign-in step is not supported yet. Please contact your administrator.'
const BAD_CREDENTIALS = 'Incorrect email or password.'

// ---- PKCE helpers ----

function base64Url(bytes: Uint8Array): string {
  let text = ''
  bytes.forEach((byte) => {
    text += String.fromCharCode(byte)
  })
  return btoa(text).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
}

function randomString(byteLength: number): string {
  const bytes = new Uint8Array(byteLength)
  crypto.getRandomValues(bytes)
  return base64Url(bytes)
}

async function challengeFor(verifier: string): Promise<string> {
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(verifier))
  return base64Url(new Uint8Array(digest))
}

// ---- Requests ----

interface FlowAuthenticator {
  authenticatorId: string
  authenticator: string
  idp: string
}

interface FlowResponse {
  flowId?: string
  flowStatus?: string
  nextStep?: { authenticators?: FlowAuthenticator[] }
  authData?: { code?: string }
}

interface TokenResponse {
  access_token?: string
  id_token?: string
  expires_in?: number
}

async function send<T>(path: string, init: RequestInit): Promise<T> {
  let response: Response
  try {
    response = await fetch(`${authConfig.baseUrl}${path}`, init)
  } catch {
    throw new AuthError(UNREACHABLE)
  }
  try {
    return (await response.json()) as T
  } catch {
    throw new AuthError(UNREACHABLE)
  }
}

function postForm<T>(path: string, fields: Record<string, string>): Promise<T> {
  return send<T>(path, {
    method: 'POST',
    headers: { Accept: 'application/json', 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams(fields),
  })
}

function postJson<T>(path: string, body: unknown): Promise<T> {
  return send<T>(path, {
    method: 'POST',
    headers: { Accept: 'application/json', 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
}

function authorizeFields(challenge: string): Record<string, string> {
  return {
    response_type: 'code',
    client_id: authConfig.clientId,
    redirect_uri: authConfig.redirectUri,
    scope: authConfig.scope,
    code_challenge: challenge,
    code_challenge_method: 'S256',
  }
}

async function exchangeCode(code: string, verifier: string, via: Session['via']): Promise<Session> {
  const tokens = await postForm<TokenResponse>('/oauth2/token', {
    grant_type: 'authorization_code',
    code,
    redirect_uri: authConfig.redirectUri,
    client_id: authConfig.clientId,
    code_verifier: verifier,
  })
  if (!tokens.access_token) throw new AuthError('We could not finish signing you in. Please try again.')
  return saveSession({
    accessToken: tokens.access_token,
    idToken: tokens.id_token ?? null,
    // Count the token as expired a little early so a request never carries one that just ran out.
    expiresAt: Date.now() + ((tokens.expires_in ?? 3600) - 30) * 1000,
    via,
  })
}

// ---- Email and password ----

export async function signInWithPassword(username: string, password: string): Promise<Session> {
  const verifier = randomString(48)
  const flow = await postForm<FlowResponse>('/oauth2/authorize', {
    ...authorizeFields(await challengeFor(verifier)),
    response_mode: 'direct',
  })

  const local = flow.nextStep?.authenticators?.find((option) => option.idp === 'LOCAL')
  if (!flow.flowId || !local) throw new AuthError(UNSUPPORTED)

  const result = await postJson<FlowResponse>('/oauth2/authn', {
    flowId: flow.flowId,
    selectedAuthenticator: { authenticatorId: local.authenticatorId, params: { username, password } },
  })

  // A wrong password is an HTTP 200 whose flowStatus says it failed.
  if (result.flowStatus === 'FAIL_INCOMPLETE') throw new AuthError(BAD_CREDENTIALS)
  if (result.flowStatus !== 'SUCCESS_COMPLETED' || !result.authData?.code) throw new AuthError(UNSUPPORTED)

  return exchangeCode(result.authData.code, verifier, 'password')
}

// ---- Google (page redirect) ----

export async function startGoogleSignIn(): Promise<void> {
  const verifier = randomString(48)
  const state = randomString(16)
  sessionStorage.setItem(PENDING_KEY, JSON.stringify({ verifier, state }))

  const url = new URL(`${authConfig.baseUrl}/oauth2/authorize`)
  const fields = { ...authorizeFields(await challengeFor(verifier)), state, fidp: 'Google' }
  Object.entries(fields).forEach(([name, value]) => url.searchParams.set(name, value))
  window.location.assign(url)
}

// Called on /auth/callback after Google: checks the state we saved, then swaps the code for tokens.
export async function completeRedirectSignIn(search: string): Promise<Session> {
  const params = new URLSearchParams(search)
  if (params.get('error')) {
    throw new AuthError(params.get('error_description') ?? 'Sign-in was cancelled.')
  }

  const pending = readPending()
  sessionStorage.removeItem(PENDING_KEY)
  const code = params.get('code')
  if (!code || !pending || pending.state !== params.get('state')) {
    throw new AuthError('This sign-in could not be verified. Please try again.')
  }
  return exchangeCode(code, pending.verifier, 'google')
}

function readPending(): { verifier: string; state: string } | null {
  try {
    const raw = sessionStorage.getItem(PENDING_KEY)
    return raw ? (JSON.parse(raw) as { verifier: string; state: string }) : null
  } catch {
    return null
  }
}

// ---- Session (kept for this browser tab only) ----

function saveSession(session: Session): Session {
  try {
    sessionStorage.setItem(SESSION_KEY, JSON.stringify(session))
  } catch {
    // The session still works for this page load if storage is blocked.
  }
  return session
}

export function loadSession(): Session | null {
  try {
    const raw = sessionStorage.getItem(SESSION_KEY)
    if (!raw) return null
    const session = JSON.parse(raw) as Session
    if (session.expiresAt <= Date.now()) {
      sessionStorage.removeItem(SESSION_KEY)
      return null
    }
    return session
  } catch {
    return null
  }
}

export function clearSession(): void {
  try {
    sessionStorage.removeItem(SESSION_KEY)
  } catch {
    // Nothing to clear.
  }
}

// A Google sign-in leaves a session at Asgardeo, so logging out must end that too.
// An email and password sign-in leaves none, so clearing our own copy is enough.
export function logoutRedirectUrl(session: Session | null): string | null {
  if (!session || session.via !== 'google') return null
  const url = new URL(`${authConfig.baseUrl}/oidc/logout`)
  if (session.idToken) url.searchParams.set('id_token_hint', session.idToken)
  url.searchParams.set('post_logout_redirect_uri', authConfig.postLogoutUri)
  return url.toString()
}
