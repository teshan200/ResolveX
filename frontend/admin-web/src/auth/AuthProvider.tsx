import { useAsgardeo } from '@asgardeo/react'
import { useEffect, useState } from 'react'
import type { ReactNode } from 'react'
import { fetchMe } from '../services/meService'
import type { Me } from '../services/meService'
import { AuthContext } from './authContext'
import type { AuthState } from './authContext'

type Fetched = { me: Me } | { error: string } | null

// Asks the backend who the signed-in user is (GET /me) once, and shares the answer with the whole app.
// The role comes from the backend, never from the token, so the front end only displays what it is told.
export function AuthProvider({ children }: { children: ReactNode }) {
  const { isSignedIn, isLoading, getAccessToken } = useAsgardeo()
  const [fetched, setFetched] = useState<Fetched>(null)

  useEffect(() => {
    if (isLoading || !isSignedIn) return
    let cancelled = false
    getAccessToken()
      .then(fetchMe)
      .then((me) => {
        if (!cancelled) setFetched({ me })
      })
      .catch((error: Error) => {
        if (!cancelled) setFetched({ error: error.message })
      })
    return () => {
      cancelled = true
    }
  }, [isLoading, isSignedIn, getAccessToken])

  let state: AuthState
  if (isLoading) state = { status: 'loading' }
  else if (!isSignedIn) state = { status: 'signed-out' }
  else if (fetched === null) state = { status: 'loading' }
  else if ('error' in fetched) state = { status: 'error', message: fetched.error }
  else state = { status: 'ready', me: fetched.me }

  return <AuthContext.Provider value={state}>{children}</AuthContext.Provider>
}
