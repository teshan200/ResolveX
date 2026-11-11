import { useCallback, useEffect, useMemo, useState } from 'react'
import type { ReactNode } from 'react'
import { fetchMe } from '../services/meService'
import type { Me } from '../services/meService'
import { AuthContext } from './authContext'
import type { AuthState, AuthValue } from './authContext'
import {
  clearSession,
  completeRedirectSignIn,
  loadSession,
  logoutRedirectUrl,
  signInWithPassword,
} from './nativeAuth'
import type { Session } from './nativeAuth'

// The answer for one specific token, so an answer for an old token is never shown for a new one.
type Fetched = { token: string; me: Me } | { token: string; error: string } | null

// Keeps the sign-in session and asks the backend who the user is (GET /me), then shares both with the whole app.
// The role comes from the backend, never from the token, so the front end only displays what it is told.
export function AuthProvider({ children }: { children: ReactNode }) {
  const [session, setSession] = useState<Session | null>(() => loadSession())
  const [fetched, setFetched] = useState<Fetched>(null)
  const token = session?.accessToken ?? null

  useEffect(() => {
    if (!token) return
    let cancelled = false
    fetchMe(token)
      .then((me) => {
        if (!cancelled) setFetched({ token, me })
      })
      .catch((error: Error) => {
        if (!cancelled) setFetched({ token, error: error.message })
      })
    return () => {
      cancelled = true
    }
  }, [token])

  const signIn = useCallback(async (email: string, password: string) => {
    setSession(await signInWithPassword(email.trim().toLowerCase(), password))
  }, [])

  const completeGoogleSignIn = useCallback(async (search: string) => {
    setSession(await completeRedirectSignIn(search))
  }, [])

  const signOut = useCallback(() => {
    const logoutUrl = logoutRedirectUrl(session)
    clearSession()
    setSession(null)
    setFetched(null)
    if (logoutUrl) window.location.assign(logoutUrl)
  }, [session])

  const value = useMemo<AuthValue>(() => {
    let state: AuthState
    if (!token) state = { status: 'signed-out' }
    else if (fetched === null || fetched.token !== token) state = { status: 'loading' }
    else if ('error' in fetched) state = { status: 'error', message: fetched.error }
    else state = { status: 'ready', me: fetched.me }
    return { ...state, signIn, completeGoogleSignIn, signOut }
  }, [token, fetched, signIn, completeGoogleSignIn, signOut])

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
