import { createContext } from 'react'
import type { Me } from '../services/meService'

// loading: signing in or asking the backend who the user is. ready: the backend answered.
export type AuthState =
  | { status: 'loading' }
  | { status: 'signed-out' }
  | { status: 'error'; message: string }
  | { status: 'ready'; me: Me }

export interface AuthActions {
  /** Email and password. Throws an AuthError with a message fit to show on the form. */
  signIn: (email: string, password: string) => Promise<void>
  /** Finishes a Google sign-in on /auth/callback, from the URL's query string. */
  completeGoogleSignIn: (search: string) => Promise<void>
  signOut: () => void
}

export type AuthValue = AuthState & AuthActions

export const AuthContext = createContext<AuthValue>({
  status: 'loading',
  signIn: () => Promise.resolve(),
  completeGoogleSignIn: () => Promise.resolve(),
  signOut: () => undefined,
})
