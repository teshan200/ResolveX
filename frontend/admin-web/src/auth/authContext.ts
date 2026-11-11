import { createContext } from 'react'
import type { Me } from '../services/meService'

// loading: signing in or asking the backend who the user is. ready: the backend answered.
export type AuthState =
  | { status: 'loading' }
  | { status: 'signed-out' }
  | { status: 'error'; message: string }
  | { status: 'ready'; me: Me }

export const AuthContext = createContext<AuthState>({ status: 'loading' })
