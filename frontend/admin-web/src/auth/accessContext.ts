import { createContext } from 'react'
import type { Access } from '../services/subscriptionService'

export const AccessContext = createContext<Access | null>(null)
