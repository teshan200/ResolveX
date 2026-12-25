import type { TagTone } from '../components/ui'
import { formatDate, formatDateTime } from '../features/platform/format'
import type {
  AdminUserList,
  Company,
  CompanyDetail,
  CompanyFilter,
  CompanyList,
  CompanyQuery,
  CompanyStatus,
  SuspendRequest,
} from '../types/company'
import { API_BASE_URL, ApiError, authedJson, ORG_API_URL } from './api'

// Companies come from tenant-service (/api/v1/platform/companies). Some columns on these screens have no
// source yet, so they are filled with sample values: see `sampleExtras`. The admin users list further down
// is still sample data as a whole.

const PATH = '/api/v1/platform/companies'
const PAGE_SIZE = 10

type ApiStatus = 'ACTIVE' | 'TRIAL' | 'PAST_DUE' | 'SUSPENDED' | 'PENDING'

interface ApiCompany {
  id: string
  name: string
  status: ApiStatus
  createdAt: string
  lastActivityAt: string | null
  users: number
  admin: { name: string; email: string; lastSeenAt: string | null } | null
  subscription: {
    planId: 'BASIC' | 'PRO' | 'ENTERPRISE'
    planName: string
    outlets: number
    amount: number
    status: 'TRIALING' | 'ACTIVE' | 'PAST_DUE' | 'CANCELLED'
    pastDueSince: string | null
    graceEndsAt: string | null
    graceExtraDays: number
    charging: boolean
  } | null
}

interface ApiCompanyPage {
  companies: ApiCompany[]
  total: number
  pageCount: number
  counts: Record<'ALL' | ApiStatus, number>
}

const statusLabels: Record<ApiStatus, CompanyStatus> = {
  ACTIVE: 'Active',
  TRIAL: 'Trial',
  PAST_DUE: 'Past due',
  SUSPENDED: 'Suspended',
  PENDING: 'Pending verification',
}

const filterParams: Record<CompanyFilter, ApiStatus | null> = {
  All: null,
  Active: 'ACTIVE',
  Trial: 'TRIAL',
  'Past due': 'PAST_DUE',
  Suspended: 'SUSPENDED',
  Pending: 'PENDING',
}

const planTones: Record<string, TagTone> = { BASIC: 'neutral', PRO: 'info', ENTERPRISE: 'brand' }
const planCapacity: Record<string, number> = { BASIC: 3, PRO: 15 }

const initials = (name: string) =>
  name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((word) => word[0].toUpperCase())
    .join('')

// SAMPLE DATA. Tickets and SLA live in feedback- and sla-service, and the PayHere failure details are not
// stored. They are worked out from the company id so that a company shows the same values on every load.
// Replace each one as its real source is connected.
function sampleExtras(company: ApiCompany) {
  const seed = [...company.id].reduce((total, char) => (total * 31 + char.charCodeAt(0)) % 100_000, 7)
  return {
    tickets30d: (40 + (seed % 900)).toLocaleString('en-US'),
    slaBreach: `${(1 + (seed % 40) / 10).toFixed(1)}%`,
    retries: '3 of 3 failed',
    failureReason: 'insufficient funds',
    emailsSent: 2,
  }
}

// Branches live in org-service. If it cannot be reached, the screens show a dash and everything else works.
async function branchCounts(ids: string[]): Promise<Record<string, number>> {
  if (ids.length === 0) return {}
  try {
    const params = new URLSearchParams({ companyIds: ids.join(',') })
    return await authedJson<Record<string, number>>(ORG_API_URL, 'GET', `/api/v1/platform/branch-counts?${params}`)
  } catch {
    return {}
  }
}

const lastSeen = (iso: string | null | undefined) => (iso ? formatDateTime(iso) : '—')

function toCompany(company: ApiCompany, branches: Record<string, number>): Company {
  const plan = company.subscription
  const adminName = company.admin?.name ?? 'No administrator'
  return {
    id: company.id,
    tenantId: `tn_${company.id.slice(0, 6)}`,
    name: company.name,
    initials: initials(company.name),
    plan: plan?.planName ?? null,
    planTone: planTones[plan?.planId ?? 'BASIC'],
    branches: branches[company.id] ?? null,
    users: company.users,
    status: statusLabels[company.status],
    // A trial pays nothing yet.
    planPrice: plan && plan.status !== 'TRIALING' ? plan.amount : null,
    lastActivity: lastSeen(company.lastActivityAt),
    admin: {
      name: adminName,
      initials: initials(adminName),
      role: 'Tenant Admin',
      email: company.admin?.email ?? '—',
      lastSignIn: lastSeen(company.admin?.lastSeenAt),
    },
  }
}

function toDetail(company: ApiCompany, branches: Record<string, number>): CompanyDetail {
  const extras = sampleExtras(company)
  const plan = company.subscription
  return {
    ...toCompany(company, branches),
    createdAt: formatDate(company.createdAt),
    planCapacity: planCapacity[plan?.planId ?? ''] ?? 0,
    tickets30d: extras.tickets30d,
    slaBreach: extras.slaBreach,
    charging: plan?.charging ?? false,
    invoice:
      plan?.pastDueSince && plan.graceEndsAt
        ? {
            failedOn: formatDate(plan.pastDueSince),
            graceEnds: formatDate(plan.graceEndsAt),
            amount: plan.amount,
            graceExtraDays: plan.graceExtraDays,
            retries: extras.retries,
            reason: extras.failureReason,
            emailsSent: extras.emailsSent,
          }
        : undefined,
  }
}

const withBranches = async (company: ApiCompany) => toDetail(company, await branchCounts([company.id]))

const call = <T>(method: 'GET' | 'POST' | 'DELETE', path: string, body?: unknown) =>
  authedJson<T>(API_BASE_URL, method, path, body)

export async function getCompanies({ search, filter, page }: CompanyQuery): Promise<CompanyList> {
  const params = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE) })
  if (search.trim()) params.set('search', search.trim())
  const status = filterParams[filter]
  if (status) params.set('status', status)

  const result = await call<ApiCompanyPage>('GET', `${PATH}?${params}`)
  const branches = await branchCounts(result.companies.map((company) => company.id))
  return {
    companies: result.companies.map((company) => toCompany(company, branches)),
    total: result.total,
    pageCount: result.pageCount,
    counts: {
      All: result.counts.ALL,
      Active: result.counts.ACTIVE,
      Trial: result.counts.TRIAL,
      'Past due': result.counts.PAST_DUE,
      Suspended: result.counts.SUSPENDED,
      Pending: result.counts.PENDING,
    },
  }
}

// undefined when there is no such company.
export async function getCompany(id: string): Promise<CompanyDetail | undefined> {
  // Screens that still use sample data link to made-up company ids, which the server cannot read.
  if (!/^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i.test(id)) return undefined
  try {
    return withBranches(await call<ApiCompany>('GET', `${PATH}/${encodeURIComponent(id)}`))
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) return undefined
    throw error
  }
}

export async function suspendCompany(id: string, request: SuspendRequest): Promise<CompanyDetail> {
  return withBranches(await call<ApiCompany>('POST', `${PATH}/${id}/suspend`, request))
}

export async function reactivateCompany(id: string, reason: string): Promise<CompanyDetail> {
  return withBranches(await call<ApiCompany>('POST', `${PATH}/${id}/reactivate`, { reason }))
}

export async function extendGracePeriod(id: string, days: number, reason: string): Promise<CompanyDetail> {
  return withBranches(await call<ApiCompany>('POST', `${PATH}/${id}/extend-grace`, { days, reason }))
}

export async function deleteCompany(id: string, reason: string): Promise<void> {
  await call('DELETE', `${PATH}/${id}`, { reason })
}

// Everything below is still sample data: there is no admin users endpoint yet.

function delay(ms = 400) {
  return new Promise((resolve) => setTimeout(resolve, ms))
}

const sampleAdmins: Company[] = [
  {
    id: 'spice-garden',
    tenantId: 'tn_4be210',
    name: 'Spice Garden Holdings',
    initials: 'SG',
    plan: 'Enterprise',
    planTone: 'info',
    branches: 32,
    users: 486,
    status: 'Active',
    planPrice: 71000,
    lastActivity: '2 min ago',
    admin: {
      name: 'Marcus Vance',
      initials: 'MV',
      role: 'Tenant Admin',
      email: 'marcus.vance@spicegarden.lk',
      lastSignIn: 'Today 09:12',
    },
  },
  {
    id: 'bistrogate',
    tenantId: 'tn_3a19cd',
    name: 'BistroGate Restaurant Group',
    initials: 'BG',
    plan: 'Enterprise',
    planTone: 'brand',
    branches: 58,
    users: 1204,
    status: 'Active',
    planPrice: 149000,
    lastActivity: 'Now',
    admin: {
      name: 'Ruwan Fernando',
      initials: 'RF',
      role: 'Tenant Admin',
      email: 'ruwan@bistrogate.com',
      lastSignIn: 'Today 10:40',
    },
  },
  {
    id: 'ceylon-curry',
    tenantId: 'tn_91b0e2',
    name: 'Ceylon Curry Co.',
    initials: 'CC',
    plan: 'Basic',
    planTone: 'neutral',
    branches: 3,
    users: 28,
    status: 'Trial',
    planPrice: null,
    lastActivity: '1 h ago',
    admin: {
      name: 'Ishara Dias',
      initials: 'ID',
      role: 'Tenant Admin',
      email: 'ishara@ceyloncurry.lk',
      lastSignIn: 'Today 08:55',
    },
  },
  {
    id: 'harbour-grill',
    tenantId: 'tn_7f3a91',
    name: 'Harbour Grill',
    initials: 'HG',
    plan: 'Pro',
    planTone: 'info',
    branches: 7,
    users: 96,
    status: 'Past due',
    planPrice: 30000,
    lastActivity: 'Yesterday',
    admin: {
      name: 'Sanjeewa Herath',
      initials: 'SH',
      role: 'Tenant Admin',
      email: 'sanjeewa@harbourgrill.lk',
      lastSignIn: 'Yesterday 21:14',
    },
  },
  {
    id: 'urban-kottu',
    tenantId: 'tn_2c81aa',
    name: 'Urban Kottu Bar',
    initials: 'UK',
    plan: 'Basic',
    planTone: 'neutral',
    branches: 2,
    users: 19,
    status: 'Suspended',
    planPrice: null,
    lastActivity: '12 days ago',
    admin: {
      name: 'Kasun Wijeratne',
      initials: 'KW',
      role: 'Tenant Admin',
      email: 'kasun@urbankottu.lk',
      lastSignIn: '14 Oct 18:30',
    },
  },
  {
    id: 'lotus-tea',
    tenantId: 'tn_5d0c77',
    name: 'Lotus Tea Rooms',
    initials: 'LT',
    plan: null,
    planTone: 'neutral',
    branches: null,
    users: 1,
    status: 'Pending verification',
    planPrice: null,
    lastActivity: '—',
    admin: {
      name: 'Tharushi Peiris',
      initials: 'TP',
      role: 'Tenant Admin',
      email: 'tharushi@lotustea.lk',
      lastSignIn: '—',
    },
  },
]

// GET /admin/tenant-admins
export async function getAdminUsers(): Promise<AdminUserList> {
  await delay()
  // The mock returns the same rows for every page.
  return {
    total: 134,
    pageCount: 13,
    admins: sampleAdmins.map((company) => ({
      name: company.admin.name,
      initials: company.admin.initials,
      role: 'Tenant admin',
      email: company.admin.email,
      companyName: company.name,
      tenantId: company.tenantId,
    })),
  }
}
