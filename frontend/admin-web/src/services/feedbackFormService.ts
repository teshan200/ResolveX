import { feedbackForms as sampleForms } from '../features/tenant-admin/mocks'
import type { FormStatus } from '../features/tenant-admin/mocks'
import { authedJson } from './api'

// Feedback forms (feedback-service). No gateway exists yet, so the web app calls the service directly.
export const FEEDBACK_API_URL = import.meta.env.VITE_FEEDBACK_API_URL ?? 'http://localhost:8083'

// Set VITE_FEEDBACK_MOCK=true in .env to show the built-in sample forms instead of calling feedback-service.
const useMock = import.meta.env.VITE_FEEDBACK_MOCK === 'true'

export type FormSortKey = 'name' | 'status' | 'responses' | 'completion' | 'updated'

export interface FormFilter {
  status?: 'All' | FormStatus
  search?: string
  sort?: { key: FormSortKey; direction: 'asc' | 'desc' } | null
}

/** One row of the Feedback forms table. */
export interface FormRow {
  /** The version shown on this row. A live form with a newer draft has two rows. */
  id: string
  /** Opens the builder. Null when the row cannot be opened (sample rows other than the v5 draft). */
  formId: string | null
  name: string
  /** Where the form is used. Comes from QR codes, which do not exist yet, so it is null for real forms. */
  scope: string | null
  version: string
  status: FormStatus
  /** Responses in the last 30 days. Null until submissions exist. */
  responses: string | null
  /** Completion rate in percent. Null until submissions exist. */
  completion: number | null
  /** "2 min ago", "Yesterday", "Mar 2026". */
  updated: string
}

export interface FormList {
  items: FormRow[]
  total: number
  counts: { all: number; published: number; draft: number; inactive: number }
}

/** What feedback-service sends for a row. */
interface FormRowView {
  id: string
  formId: string
  name: string
  scope: string | null
  version: string
  status: FormStatus
  responses: number | null
  completion: number | null
  updatedAt: string
}

const MINUTE = 60_000
const HOUR = 60 * MINUTE
const DAY = 24 * HOUR

/** The "Updated" column, in the same words as the Figma list: "2 min ago", "Yesterday", "1 week ago", "Mar 2026". */
export function updatedLabel(iso: string, now = Date.now()): string {
  const then = new Date(iso).getTime()
  const ago = Math.max(0, now - then)
  if (ago < MINUTE) return 'Just now'
  if (ago < HOUR) return `${Math.floor(ago / MINUTE)} min ago`
  if (ago < DAY) {
    const hours = Math.floor(ago / HOUR)
    return `${hours} ${hours === 1 ? 'hour' : 'hours'} ago`
  }
  const days = Math.floor(ago / DAY)
  if (days === 1) return 'Yesterday'
  if (days < 7) return `${days} days ago`
  if (days < 30) {
    const weeks = Math.floor(days / 7)
    return `${weeks} ${weeks === 1 ? 'week' : 'weeks'} ago`
  }
  return new Date(iso).toLocaleDateString('en-GB', { month: 'short', year: 'numeric' })
}

function toRow(view: FormRowView): FormRow {
  return {
    id: view.id,
    formId: view.formId,
    name: view.name,
    scope: view.scope,
    version: view.version,
    status: view.status,
    responses: view.responses === null ? null : view.responses.toLocaleString('en-US'),
    completion: view.completion,
    updated: updatedLabel(view.updatedAt),
  }
}

export async function listForms(filter: FormFilter = {}): Promise<FormList> {
  if (useMock) return mockListForms(filter)
  const { status = 'All', search = '', sort = null } = filter
  const query = new URLSearchParams({ status })
  if (search.trim()) query.set('search', search.trim())
  if (sort) {
    query.set('sort', sort.key)
    query.set('direction', sort.direction)
  }
  const list = await authedJson<Omit<FormList, 'items'> & { items: FormRowView[] }>(
    FEEDBACK_API_URL,
    'GET',
    `/api/v1/forms?${query}`,
  )
  return { ...list, items: list.items.map(toRow) }
}

// ---- Sample data (VITE_FEEDBACK_MOCK=true) ----

const statusRank: Record<FormStatus, number> = { Published: 3, Draft: 2, Inactive: 1 }

async function mockListForms({ status = 'All', search = '', sort = null }: FormFilter): Promise<FormList> {
  await new Promise((resolve) => setTimeout(resolve, 200))
  const q = search.trim().toLowerCase()
  const matched = sampleForms.filter(
    (f) =>
      (status === 'All' || f.status === status) &&
      (!q || f.name.toLowerCase().includes(q) || f.scope.toLowerCase().includes(q)),
  )
  const responseCount = (f: (typeof sampleForms)[number]) => (f.responses ? Number(f.responses.replace(/,/g, '')) : -1)
  if (sort) {
    const dir = sort.direction === 'asc' ? 1 : -1
    matched.sort((a, b) => {
      switch (sort.key) {
        case 'name':
          return dir * a.name.localeCompare(b.name)
        case 'status':
          return dir * (statusRank[a.status] - statusRank[b.status])
        case 'responses':
          return dir * (responseCount(a) - responseCount(b))
        case 'completion':
          return dir * ((a.completion ?? -1) - (b.completion ?? -1))
        default:
          return dir * (a.updatedOrder - b.updatedOrder)
      }
    })
  }
  const countOf = (s: FormStatus) => sampleForms.filter((f) => f.status === s).length
  return {
    items: matched.map((f) => ({
      id: f.id,
      // Only the v5 draft has a builder screen in the sample data.
      formId: f.id === 'f4' ? f.id : null,
      name: f.name,
      scope: f.scope,
      version: f.version,
      status: f.status,
      responses: f.responses ?? null,
      completion: f.completion ?? null,
      updated: f.updated,
    })),
    total: matched.length,
    counts: {
      all: sampleForms.length,
      published: countOf('Published'),
      draft: countOf('Draft'),
      inactive: countOf('Inactive'),
    },
  }
}
