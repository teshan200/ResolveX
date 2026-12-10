import { getJson } from './api'

export type UserRole = 'SUPER_ADMIN' | 'TENANT_ADMIN' | 'BRANCH_MANAGER' | 'STAFF'

// GET /api/v1/me. `registered` is false for someone who signed in but has no workspace;
// `enabled` is true only for an active user of an active tenant.
export interface Me {
  subject: string
  email: string | null
  name: string | null
  registered: boolean
  enabled: boolean
  role: UserRole | null
  tenant: { id: string; name: string; status: 'PENDING' | 'ACTIVE' | 'SUSPENDED' } | null
}

export function fetchMe(accessToken: string): Promise<Me> {
  return getJson<Me>('/api/v1/me', accessToken)
}

// Why a signed-in account cannot use the web app yet, or null when it can.
export function accessProblem(me: Me): { title: string; message: string } | null {
  if (!me.registered) {
    return {
      title: 'No workspace yet',
      message:
        'You signed in, but this account is not part of a company. Create a company account to continue.',
    }
  }
  if (!me.enabled) {
    return {
      title: 'Workspace not active',
      message: 'Your company is waiting for email verification, or the account has been suspended.',
    }
  }
  if (areaForRole(me.role) === null) {
    return { title: 'Use the mobile app', message: 'Your role does not have access to the web dashboard.' }
  }
  return null
}

// The web app has an area for each of these roles. Staff use the mobile app instead.
export function areaForRole(role: UserRole | null): string | null {
  switch (role) {
    case 'SUPER_ADMIN':
      return '/super-admin'
    case 'TENANT_ADMIN':
      return '/tenant'
    case 'BRANCH_MANAGER':
      return '/branch'
    default:
      return null
  }
}
