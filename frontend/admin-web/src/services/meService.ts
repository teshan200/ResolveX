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
