import { qrCodes as sampleCodes } from '../features/tenant-admin/mocks'
import { FEEDBACK_API_URL } from './feedbackFormService'
import { authedBlob, authedJson } from './api'

// QR codes (feedback-service). A branch manager generates them for their branch; the tenant admin reviews, previews
// and enables or disables them. No gateway exists yet, so the web app calls the service directly.

// Set VITE_QR_MOCK=true in .env to show the built-in sample codes instead of calling feedback-service.
const useMock = import.meta.env.VITE_QR_MOCK === 'true'

export type QrStatusChip = 'All' | 'Enabled' | 'Disabled'

export interface QrFilter {
  search?: string
  /** Branch id. A branch manager always gets their own branch, whatever is sent. */
  branchId?: string
  formId?: string
  status?: QrStatusChip
  page?: number
  pageSize?: number
}

/** One QR code as the list and the preview show it. */
export interface QrRow {
  id: string
  /** The readable id, for example QR-COL-0001. */
  code: string
  name: string
  branchId: string
  branch: string
  formId: string
  /** "Guest feedback · Dine-in v4". */
  form: string
  createdBy: { name: string; initials: string }
  createdByRole: string
  /** "14 Mar 2026". */
  created: string
  scans: number
  enabled: boolean
}

export interface QrList {
  items: QrRow[]
  total: number
  pageCount: number
  counts: { all: number; enabled: number; disabled: number }
}

export interface QrDetail {
  row: QrRow
  /** The address inside the code. */
  scanUrl: string
  /** The code drawn by the server (an SVG string made only of numbers). */
  svg: string
}

export interface QrOption {
  id: string
  name: string
}

export interface QrFilters {
  branches: QrOption[]
  forms: QrOption[]
}

export interface QrFormOption {
  id: string
  name: string
  version: string
}

/** What feedback-service sends. */
interface QrView {
  id: string
  code: string
  name: string
  branchId: string
  branch: string
  formId: string
  form: string
  formVersion: string
  createdBy: string
  createdByRole: string
  createdAt: string
  enabled: boolean
  scans30Days: number
}

interface QrDetailView {
  qr: QrView
  scanUrl: string
  svg: string
}

function initials(name: string): string {
  const letters = name
    .trim()
    .split(/\s+/)
    .filter(Boolean)
    .map((part) => part[0])
  return (letters.length > 1 ? letters[0] + letters[letters.length - 1] : (letters[0] ?? '?')).toUpperCase()
}

function dateLabel(iso: string): string {
  return new Date(iso).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' })
}

function toRow(view: QrView): QrRow {
  return {
    id: view.id,
    code: view.code,
    name: view.name,
    branchId: view.branchId,
    branch: view.branch,
    formId: view.formId,
    form: view.formVersion ? `${view.form} ${view.formVersion}` : view.form,
    createdBy: { name: view.createdBy, initials: initials(view.createdBy) },
    createdByRole: view.createdByRole,
    created: dateLabel(view.createdAt),
    scans: view.scans30Days,
    enabled: view.enabled,
  }
}

function toDetail(view: QrDetailView): QrDetail {
  return { row: toRow(view.qr), scanUrl: view.scanUrl, svg: view.svg }
}

export async function listQrCodes(filter: QrFilter = {}): Promise<QrList> {
  if (useMock) return mockList(filter)
  const { search = '', branchId = '', formId = '', status = 'All', page = 1, pageSize = 8 } = filter
  const query = new URLSearchParams({ status, page: String(page), pageSize: String(pageSize) })
  if (search.trim()) query.set('search', search.trim())
  if (branchId) query.set('branchId', branchId)
  if (formId) query.set('formId', formId)
  const list = await authedJson<Omit<QrList, 'items'> & { items: QrView[] }>(
    FEEDBACK_API_URL,
    'GET',
    `/api/v1/qr-codes?${query}`,
  )
  return { ...list, items: list.items.map(toRow) }
}

export async function listQrFilters(): Promise<QrFilters> {
  if (useMock) return mockFilters()
  return authedJson<QrFilters>(FEEDBACK_API_URL, 'GET', '/api/v1/qr-codes/filters')
}

/** The forms a QR code can be generated for: active forms with a live version. */
export async function listQrFormOptions(): Promise<QrFormOption[]> {
  if (useMock) return []
  const result = await authedJson<{ items: QrFormOption[] }>(FEEDBACK_API_URL, 'GET', '/api/v1/qr-codes/form-options')
  return result.items
}

export async function getQrCode(id: string): Promise<QrDetail> {
  if (useMock) return mockDetail(id)
  return toDetail(await authedJson<QrDetailView>(FEEDBACK_API_URL, 'GET', `/api/v1/qr-codes/${id}`))
}

/** Branch managers only. The branch is the manager's own; it is never sent. */
export async function createQrCode(input: { name: string; formId: string }): Promise<QrDetail> {
  if (useMock) throw new Error('Generating QR codes needs the backend (VITE_QR_MOCK is on).')
  return toDetail(await authedJson<QrDetailView>(FEEDBACK_API_URL, 'POST', '/api/v1/qr-codes', input))
}

export async function setQrEnabled(id: string, enabled: boolean): Promise<QrDetail> {
  if (useMock) return mockSetEnabled(id, enabled)
  return toDetail(
    await authedJson<QrDetailView>(FEEDBACK_API_URL, 'PUT', `/api/v1/qr-codes/${id}/status`, { enabled }),
  )
}

/** Saves the picture of a code to the computer, named after its readable id. */
export async function downloadQrImage(row: Pick<QrRow, 'id' | 'code'>, format: 'png' | 'svg' = 'png'): Promise<void> {
  if (useMock) throw new Error('Downloading needs the backend (VITE_QR_MOCK is on).')
  const blob = await authedBlob(FEEDBACK_API_URL, `/api/v1/qr-codes/${row.id}/image?format=${format}`)
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `${row.code}.${format}`
  document.body.appendChild(link)
  link.click()
  link.remove()
  URL.revokeObjectURL(url)
}

// ---- Sample data (VITE_QR_MOCK=true) ----

const sampleState = new Map(sampleCodes.map((code) => [code.id, code.enabled]))

function sampleRows(): QrRow[] {
  return sampleCodes.map((code) => ({
    id: code.id,
    code: code.id,
    name: code.name,
    branchId: code.branch,
    branch: code.branch,
    formId: code.form,
    form: code.form,
    createdBy: code.createdBy,
    createdByRole: code.createdByRole,
    created: code.created,
    scans: code.scans,
    enabled: sampleState.get(code.id) ?? code.enabled,
  }))
}

function mockList(filter: QrFilter): QrList {
  const { search = '', branchId = '', formId = '', status = 'All' } = filter
  const all = sampleRows()
  const q = search.trim().toLowerCase()
  const items = all.filter(
    (row) =>
      (status === 'All' || (status === 'Enabled') === row.enabled) &&
      (!q || row.name.toLowerCase().includes(q) || row.code.toLowerCase().includes(q)) &&
      (!branchId || row.branchId === branchId) &&
      (!formId || row.formId === formId),
  )
  const enabled = all.filter((row) => row.enabled).length
  return {
    items,
    total: items.length,
    pageCount: 1,
    counts: { all: all.length, enabled, disabled: all.length - enabled },
  }
}

function mockFilters(): QrFilters {
  const rows = sampleRows()
  const unique = (pick: (row: QrRow) => QrOption) => [...new Map(rows.map((row) => [pick(row).id, pick(row)])).values()]
  return {
    branches: unique((row) => ({ id: row.branchId, name: row.branch })),
    forms: unique((row) => ({ id: row.formId, name: row.form })),
  }
}

function mockDetail(id: string): QrDetail {
  const row = sampleRows().find((r) => r.id === id)
  if (!row) throw new Error('QR code not found')
  return { row, scanUrl: `http://localhost:5175/f/${id}`, svg: '' }
}

function mockSetEnabled(id: string, enabled: boolean): QrDetail {
  sampleState.set(id, enabled)
  return mockDetail(id)
}
