export type UserRole = 'SUPER_ADMIN' | 'TENANT_ADMIN' | 'BRANCH_MANAGER' | 'STAFF';

/**
 * The answer of tenant-service `GET /api/v1/me`. `registered` is false for someone who signed in
 * but has no workspace; `enabled` is true only for an active user of an active company.
 */
export type Me = {
  subject: string;
  email: string | null;
  name: string | null;
  registered: boolean;
  enabled: boolean;
  role: UserRole | null;
  tenant: { id: string; name: string; status: 'PENDING' | 'ACTIVE' | 'SUSPENDED' } | null;
};
