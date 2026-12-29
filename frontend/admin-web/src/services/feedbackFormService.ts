import { dineInDraft, feedbackQuestion } from '../features/tenant-admin/builder'
import type { Question } from '../features/tenant-admin/builder'
import { feedbackForms as sampleForms } from '../features/tenant-admin/mocks'
import type { FormStatus } from '../features/tenant-admin/mocks'
import { ApiError, authedJson } from './api'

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

// ---- Builder ----

/** One version of a form. A published version never changes; only the draft is edited. */
export interface FormVersion {
  id: string
  number: number
  state: 'Draft' | 'Published' | 'Retired'
  name: string
  questions: Question[]
  updatedAt: string
  publishedAt: string | null
}

/** A form opened in the builder: the draft being edited and the live version customers see (either may be null). */
export interface FormDetail {
  id: string
  status: FormStatus
  active: boolean
  draft: FormVersion | null
  live: FormVersion | null
  createdAt: string
  updatedAt: string
}

export interface FormContent {
  name: string
  questions: Question[]
}

const formPath = (id: string) => `/api/v1/forms/${encodeURIComponent(id)}`

/** Every version of a form, newest first. */
export async function getVersions(id: string): Promise<FormVersion[]> {
  if (useMock) return mockGetVersions(id)
  return authedJson<FormVersion[]>(FEEDBACK_API_URL, 'GET', `${formPath(id)}/versions`)
}

/** A new form with an empty Draft v1 named "Untitled form". */
export async function createForm(): Promise<FormDetail> {
  if (useMock) return mockCreateForm()
  return authedJson<FormDetail>(FEEDBACK_API_URL, 'POST', '/api/v1/forms', {})
}

export async function getForm(id: string): Promise<FormDetail> {
  if (useMock) return mockGetForm(id)
  return authedJson<FormDetail>(FEEDBACK_API_URL, 'GET', formPath(id))
}

/** Autosave. A form whose only version is live gets a new draft; the live version never changes. */
export async function saveDraft(id: string, content: FormContent): Promise<FormDetail> {
  if (useMock) return mockSaveDraft(id, content)
  return authedJson<FormDetail>(FEEDBACK_API_URL, 'PUT', `${formPath(id)}/draft`, content)
}

/** The draft goes live and the previous live version is retired. A 400 carries field errors per question. */
export async function publishForm(id: string): Promise<FormDetail> {
  if (useMock) return mockPublish(id)
  return authedJson<FormDetail>(FEEDBACK_API_URL, 'POST', `${formPath(id)}/publish`)
}

// ---- Builder sample data (VITE_FEEDBACK_MOCK=true): the "Guest feedback · Dine-in" v5 draft of the Figma frame ----

const mockForms = new Map<string, FormDetail>()
let mockNext = 1

function mockVersion(number: number, state: FormVersion['state'], content: FormContent, at: Date): FormVersion {
  const iso = at.toISOString()
  return {
    id: `mock-v${mockNext++}`,
    number,
    state,
    name: content.name,
    questions: structuredClone(content.questions),
    updatedAt: iso,
    publishedAt: state === 'Draft' ? null : iso,
  }
}

function mockStore(): Map<string, FormDetail> {
  if (mockForms.size === 0) {
    const content = { name: 'Guest feedback · Dine-in', questions: dineInDraft }
    const twoMinAgo = new Date(Date.now() - 2 * MINUTE)
    mockForms.set('f4', {
      id: 'f4',
      status: 'Published',
      active: true,
      draft: mockVersion(5, 'Draft', content, twoMinAgo),
      live: mockVersion(4, 'Published', content, new Date(Date.now() - 2 * DAY)),
      createdAt: twoMinAgo.toISOString(),
      updatedAt: twoMinAgo.toISOString(),
    })
  }
  return mockForms
}

function mockFind(id: string): FormDetail {
  const form = mockStore().get(id)
  if (!form) throw new ApiError(404, 'Form not found')
  return form
}

async function mockCreateForm(): Promise<FormDetail> {
  await new Promise((resolve) => setTimeout(resolve, 200))
  const now = new Date()
  const form: FormDetail = {
    id: `mock-form-${mockNext++}`,
    status: 'Draft',
    active: true,
    draft: mockVersion(1, 'Draft', { name: 'Untitled form', questions: [feedbackQuestion] }, now),
    live: null,
    createdAt: now.toISOString(),
    updatedAt: now.toISOString(),
  }
  mockStore().set(form.id, form)
  return structuredClone(form)
}

async function mockGetForm(id: string): Promise<FormDetail> {
  await new Promise((resolve) => setTimeout(resolve, 200))
  return structuredClone(mockFind(id))
}

async function mockGetVersions(id: string): Promise<FormVersion[]> {
  await new Promise((resolve) => setTimeout(resolve, 200))
  const form = mockFind(id)
  return structuredClone([form.draft, form.live].filter((v): v is FormVersion => v !== null))
}

async function mockSaveDraft(id: string, content: FormContent): Promise<FormDetail> {
  await new Promise((resolve) => setTimeout(resolve, 200))
  const form = mockFind(id)
  const number = form.draft?.number ?? (form.live?.number ?? 0) + 1
  form.draft = mockVersion(number, 'Draft', content, new Date())
  form.updatedAt = form.draft.updatedAt
  return structuredClone(form)
}

async function mockPublish(id: string): Promise<FormDetail> {
  await new Promise((resolve) => setTimeout(resolve, 200))
  const form = mockFind(id)
  if (!form.draft) throw new ApiError(409, 'There are no unpublished changes to publish.')
  form.live = { ...form.draft, state: 'Published', publishedAt: new Date().toISOString() }
  form.draft = null
  if (form.active) form.status = 'Published'
  return structuredClone(form)
}
