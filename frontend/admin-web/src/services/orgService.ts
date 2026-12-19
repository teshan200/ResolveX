import {
  BRANCH_MANAGER_DESIGNATION,
  branchDetails,
  branchPageCount,
  branchTotals,
  branches as seedBranches,
  defaultBranchDetail,
  colomboEmployeeTotals,
  employeePageCount,
  employeeProfiles,
  employeesPerDesignation,
  employeeTotals,
  employees as seedEmployees,
  hierarchy as seedHierarchy,
} from '../features/org/mocks'
import { ApiError, ORG_API_URL, authedJson } from './api'
import type { ActiveStatus, Branch, BranchDetail, Employee, ProfileComplaint, Hierarchy, HierarchyLevel } from '../features/org/types'

// Mock implementation. Replace the bodies with real calls when the backend is ready.

function delay(ms = 400) {
  return new Promise((resolve) => setTimeout(resolve, ms))
}

/** A rule the UI shows as an error (for example "Designation Conflict"). */
export class OrgError extends Error {
  code: 'branch-has-manager' | 'not-in-hierarchy' | 'invalid-hierarchy' | 'not-found' | 'invalid-input'

  constructor(code: OrgError['code'], message: string) {
    super(message)
    this.code = code
  }
}

let branchStore: Branch[] = structuredClone(seedBranches)
let employeeStore: Employee[] = structuredClone(seedEmployees)
let hierarchyStore: Hierarchy = structuredClone(seedHierarchy)

const initialsOf = (name: string) =>
  name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0].toUpperCase())
    .join('')

const slug = (text: string) => text.toLowerCase().trim().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '')

const ordinaryLevels = (h: Hierarchy) => h.levels.filter((l) => !l.reserved)

/** Designations placed on a level. Branch Manager is reserved and is assigned from Edit employee. */
function placedDesignations(h: Hierarchy) {
  return ordinaryLevels(h).flatMap((l) => l.designations)
}

export function levelOf(designation: string): number | null {
  const found = hierarchyStore.levels.find((l) => l.designations.includes(designation))
  return found ? found.level : null
}

// ---------------------------------------------------------------- Branches

export interface BranchFilter {
  search?: string
  /** 'any' | 'assigned' | 'none' (no manager) | an employee id. */
  manager?: string
  status?: ActiveStatus | 'All' | 'No manager'
  page?: number
  pageSize?: number
}

export interface BranchRow extends Branch {
  manager: Employee | null
}

export interface BranchList {
  items: BranchRow[]
  total: number
  pageCount: number
  counts: { all: number; active: number; inactive: number; noManager: number }
}

const branchCounts = (list: Branch[]) => ({
  all: list.length,
  active: list.filter((b) => b.status === 'Active').length,
  inactive: list.filter((b) => b.status === 'Inactive').length,
  noManager: list.filter((b) => b.managerId === null).length,
})

const seedBranchCounts = branchCounts(seedBranches)

async function mockListBranches(filter: BranchFilter = {}): Promise<BranchList> {
  await delay()
  const query = filter.search?.trim().toLowerCase() ?? ''
  const { page = 1, pageSize = 6, manager = 'any', status = 'All' } = filter

  const matched = branchStore.filter((b) => {
    if (query && !`${b.name} ${b.address} ${b.email}`.toLowerCase().includes(query)) return false
    if (manager === 'none' && b.managerId !== null) return false
    if (manager === 'assigned' && b.managerId === null) return false
    if (!['any', 'none', 'assigned'].includes(manager) && b.managerId !== manager) return false
    if (status === 'No manager') return b.managerId === null
    if (status !== 'All') return b.status === status
    return true
  })

  // The sample data holds a few rows, but the screen reports the full company (32 branches).
  // The totals start from the Figma figures and follow any change made to the sample rows.
  const now = branchCounts(branchStore)
  const counts = {
    all: branchTotals.all + now.all - seedBranchCounts.all,
    active: branchTotals.active + now.active - seedBranchCounts.active,
    inactive: branchTotals.inactive + now.inactive - seedBranchCounts.inactive,
    noManager: branchTotals.noManager + now.noManager - seedBranchCounts.noManager,
  }
  const unfiltered = !query && manager === 'any'
  const statusTotal = { All: counts.all, Active: counts.active, Inactive: counts.inactive, 'No manager': counts.noManager }
  const total = unfiltered ? statusTotal[status] : matched.length
  const pageCount = unfiltered && status === 'All' ? branchPageCount : Math.max(1, Math.ceil(total / pageSize))

  return {
    items: matched.slice((page - 1) * pageSize, page * pageSize).map((b) => ({
      ...b,
      manager: employeeStore.find((e) => e.id === b.managerId) ?? null,
    })),
    total,
    pageCount,
    counts,
  }
}

export interface BranchDetailResult {
  branch: Branch
  manager: EmployeeRow | null
  detail: BranchDetail
}

async function mockGetBranchDetail(id: string): Promise<BranchDetailResult> {
  await delay()
  const branch = branchStore.find((b) => b.id === id)
  if (!branch) throw new OrgError('not-found', 'Branch not found')
  const manager = employeeStore.find((e) => e.id === branch.managerId)
  return {
    branch: structuredClone(branch),
    manager: manager ? withLevel(manager) : null,
    detail: structuredClone(branchDetails[id] ?? defaultBranchDetail),
  }
}

async function mockGetBranch(id: string): Promise<Branch> {
  await delay()
  const branch = branchStore.find((b) => b.id === id)
  if (!branch) throw new OrgError('not-found', 'Branch not found')
  return structuredClone(branch)
}

/** A branch can be added without a manager. It shows as Unassigned until one is set in Employees. */
async function mockAddBranch(
  input: Pick<Branch, 'name' | 'address' | 'phone' | 'email'> & { status?: ActiveStatus },
): Promise<Branch> {
  await delay()
  const { status = 'Active', ...fields } = input
  const branch: Branch = { ...fields, id: slug(input.name), managerId: null, staffCount: 0, status }
  branchStore = [...branchStore, branch]
  return branch
}

async function mockUpdateBranch(
  id: string,
  changes: Partial<Pick<Branch, 'name' | 'address' | 'phone' | 'email' | 'status'>>,
): Promise<Branch> {
  await delay()
  const branch = branchStore.find((b) => b.id === id)
  if (!branch) throw new OrgError('not-found', 'Branch not found')
  Object.assign(branch, changes)
  return structuredClone(branch)
}

async function mockSetBranchStatus(id: string, status: ActiveStatus): Promise<Branch> {
  await delay()
  const branch = branchStore.find((b) => b.id === id)
  if (!branch) throw new OrgError('not-found', 'Branch not found')
  branch.status = status
  return structuredClone(branch)
}


// ---- Real branches (org-service). Set VITE_ORG_MOCK=true in .env to use the sample data below instead. ----

const useMock = import.meta.env.VITE_ORG_MOCK === 'true'

const orgGet = <T,>(path: string) => authedJson<T>(ORG_API_URL, 'GET', path)

/** "2026-03-14T10:00:00Z" becomes "14 Mar 2026", the way the screens show dates. */
function shortDate(iso: string | null): string | null {
  if (!iso) return null
  return new Date(iso).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' })
}

type BranchFields = Pick<Branch, 'name' | 'address' | 'phone' | 'email'>

export async function listBranches(filter: BranchFilter = {}): Promise<BranchList> {
  if (useMock) return mockListBranches(filter)
  const { search = '', manager = 'any', status = 'All', page = 1, pageSize = 6 } = filter
  const query = new URLSearchParams({ search, manager, status, page: String(page), pageSize: String(pageSize) })
  const list = await orgGet<Omit<BranchList, 'items'> & { items: (Omit<BranchRow, 'manager'> & { manager: EmployeeView | null })[] }>(
    `/api/v1/branches?${query}`,
  )
  return { ...list, items: list.items.map((row) => ({ ...row, manager: row.manager ? toRow(row.manager) : null })) }
}

export async function getBranchDetail(id: string): Promise<BranchDetailResult> {
  if (useMock) return mockGetBranchDetail(id)
  try {
    const result = await orgGet<{
      branch: Branch
      manager: EmployeeView | null
      detail: {
        createdAt: string
        managerSince: string | null
        qrCodes: number
        openComplaints: number
        slaBreachRate: string | null
      }
    }>(`/api/v1/branches/${encodeURIComponent(id)}`)
    const { detail } = result
    return {
      branch: result.branch,
      manager: result.manager ? toRow(result.manager) : null,
      detail: {
        createdAt: shortDate(detail.createdAt) ?? '',
        managerSince: shortDate(detail.managerSince),
        qrCodes: detail.qrCodes,
        openComplaints: detail.openComplaints,
        slaBreachRate: detail.slaBreachRate ?? '0%',
      },
    }
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) throw new OrgError('not-found', 'Branch not found')
    throw error
  }
}

export async function getBranch(id: string): Promise<Branch> {
  if (useMock) return mockGetBranch(id)
  return (await getBranchDetail(id)).branch
}

/** A branch can be added without a manager. It shows as Unassigned until one is set in Employees. */
export async function addBranch(input: BranchFields & { status?: ActiveStatus }): Promise<Branch> {
  if (useMock) return mockAddBranch(input)
  return authedJson<Branch>(ORG_API_URL, 'POST', '/api/v1/branches', input)
}

export async function updateBranch(
  id: string,
  changes: Partial<BranchFields & { status: ActiveStatus }>,
): Promise<Branch> {
  if (useMock) return mockUpdateBranch(id, changes)
  return authedJson<Branch>(ORG_API_URL, 'PATCH', `/api/v1/branches/${encodeURIComponent(id)}`, changes)
}

export async function setBranchStatus(id: string, status: ActiveStatus): Promise<Branch> {
  if (useMock) return mockSetBranchStatus(id, status)
  return updateBranch(id, { status })
}

// --------------------------------------------------------------- Employees

export type EmployeeSortKey = 'name' | 'level' | 'lastActive'

export interface EmployeeFilter {
  search?: string
  /** A branch id, or 'All'. A Branch Manager's list is always scoped to their own branch. */
  branchId?: string
  designation?: string
  /** Hierarchy level number, or 'All'. */
  level?: number | 'All'
  status?: ActiveStatus | 'All'
  sort?: { key: EmployeeSortKey; direction: 'asc' | 'desc' }
  /** Employee ids to list first, in this order. Everyone else follows in their usual order. */
  order?: string[]
  page?: number
  pageSize?: number
}

export interface EmployeeRow extends Employee {
  /** Null when the designation is not in the hierarchy. */
  level: number | null
  branchName: string
}

export interface EmployeeList {
  items: EmployeeRow[]
  total: number
  pageCount: number
  counts: { all: number; active: number; inactive: number }
  /** Employees whose designation is no longer in the hierarchy. They are flagged, not changed. */
  needsDesignation: EmployeeRow[]
}

const withLevel = (e: Employee): EmployeeRow => ({
  ...e,
  level:
    e.designation === BRANCH_MANAGER_DESIGNATION
      ? (hierarchyStore.levels.find((l) => l.name === BRANCH_MANAGER_DESIGNATION)?.level ?? null)
      : levelOf(e.designation),
  branchName: branchStore.find((b) => b.id === e.branchId)?.name ?? '',
})

/** Rough "minutes ago" of a last-active label. Only used to sort the column. */
function minutesAgo(label: string): number {
  if (label === 'Now' || label.startsWith('Invited')) return 0
  const minutes = label.match(/^(\d+) min ago$/)
  if (minutes) return Number(minutes[1])
  const hours = label.match(/^(\d+) h ago$/)
  if (hours) return Number(hours[1]) * 60
  if (label.startsWith('Today')) return 12 * 60
  if (label === 'Yesterday') return 24 * 60
  return 10_000
}

const employeeCounts = (list: Employee[]) => ({
  all: list.length,
  active: list.filter((e) => e.status === 'Active').length,
  inactive: list.filter((e) => e.status === 'Inactive').length,
})

async function mockListEmployees(filter: EmployeeFilter = {}): Promise<EmployeeList> {
  await delay()
  const query = filter.search?.trim().toLowerCase() ?? ''
  const {
    page = 1,
    pageSize = 9,
    branchId = 'All',
    designation = 'All',
    level = 'All',
    status = 'All',
    sort,
    order,
  } = filter

  // A Branch Manager's list leaves out the manager's own record.
  const listed = (e: Employee) => !inBranchArea() || e.designation !== BRANCH_MANAGER_DESIGNATION
  const scoped = employeeStore
    .filter((e) => (branchId === 'All' || e.branchId === branchId) && listed(e))
    .map(withLevel)
  const matched = scoped.filter((e) => {
    if (query && !`${e.name} ${e.email}`.toLowerCase().includes(query)) return false
    if (designation !== 'All' && e.designation !== designation) return false
    if (level !== 'All' && e.level !== level) return false
    if (status !== 'All' && e.status !== status) return false
    return true
  })

  if (sort) {
    const direction = sort.direction === 'asc' ? 1 : -1
    const value = (e: EmployeeRow) =>
      sort.key === 'name' ? e.name.toLowerCase() : sort.key === 'level' ? (e.level ?? 0) : minutesAgo(e.lastActive)
    matched.sort((x, y) => (value(x) < value(y) ? -1 : value(x) > value(y) ? 1 : 0) * direction)
  }

  if (order && !sort) {
    const rank = (id: string) => order.indexOf(id)
    matched.sort((x, y) => rank(x.id) - rank(y.id))
  }

  // The sample data holds a few rows, but the screen reports the whole company (486 employees).
  // Totals start from the Figma figures and follow any change made to the sample rows.
  // The whole company starts from 486 and the Colombo branch from 38. Other branches count their rows.
  const colombo = inBranchArea()
    ? { ...colomboEmployeeTotals, all: colomboEmployeeTotals.all - 1, active: colomboEmployeeTotals.active - 1 }
    : colomboEmployeeTotals
  const baseline = branchId === 'All' ? employeeTotals : branchId === 'colombo' ? colombo : null
  const now = employeeCounts(employeeStore.filter((e) => (branchId === 'All' || e.branchId === branchId) && listed(e)))
  const seed = employeeCounts(seedEmployees.filter((e) => (branchId === 'All' || e.branchId === branchId) && listed(e)))
  const counts = baseline
    ? {
        all: baseline.all + now.all - seed.all,
        active: baseline.active + now.active - seed.active,
        inactive: baseline.inactive + now.inactive - seed.inactive,
      }
    : now
  const unfiltered = !query && baseline !== null && designation === 'All' && level === 'All'
  const statusTotal = { All: counts.all, Active: counts.active, Inactive: counts.inactive }
  const total = unfiltered ? statusTotal[status] : matched.length
  const pageCount = unfiltered && status === 'All' ? employeePageCount : Math.max(1, Math.ceil(total / pageSize))

  return {
    items: matched.slice((page - 1) * pageSize, page * pageSize),
    total,
    pageCount,
    counts,
    needsDesignation: scoped.filter((e) => e.level === null),
  }
}

async function mockGetEmployee(id: string): Promise<EmployeeRow> {
  await delay()
  const employee = employeeStore.find((e) => e.id === id)
  if (!employee) throw new OrgError('not-found', 'Employee not found')
  return withLevel(employee)
}

export interface EmployeeProfile {
  employee: EmployeeRow
  slaMet: string
  complaints: ProfileComplaint[]
}

async function mockGetEmployeeProfile(id: string): Promise<EmployeeProfile> {
  await delay(150)
  const employee = employeeStore.find((e) => e.id === id)
  if (!employee) throw new OrgError('not-found', 'Employee not found')
  const profile = employeeProfiles[id]
  return {
    employee: withLevel(employee),
    slaMet: profile?.slaMet ?? '—',
    complaints: profile?.complaints ?? [],
  }
}

/** Branch ids and names for the Branch dropdown ("Choose from your company's branches"). */
export interface BranchOption {
  id: string
  name: string
  managerId: string | null
  managerName: string | null
}

async function mockListBranchOptions(): Promise<BranchOption[]> {
  await delay(100)
  return branchStore.map((b) => ({
    id: b.id,
    name: b.name,
    managerId: b.managerId,
    managerName: employeeStore.find((e) => e.id === b.managerId)?.name ?? null,
  }))
}

export interface DesignationGroup {
  level: number
  name: string
  designations: string[]
}

/**
 * Designations offered when adding or editing, grouped by level (highest first).
 * Only designations placed in the hierarchy are offered, and Branch Manager is left out because it is
 * assigned from Edit employee. No groups at all is the "No eligible designations" state.
 */
async function mockListEligibleDesignations(): Promise<DesignationGroup[]> {
  await delay(100)
  return ordinaryLevels(hierarchyStore)
    .filter((l) => l.designations.length > 0)
    .sort((a, b) => b.level - a.level)
    .map((l) => ({ level: l.level, name: l.name, designations: [...l.designations] }))
}

/** How many designations the company has defined but not placed in the hierarchy. */
const mockCountUnusedDesignations = () => hierarchyStore.unused.length

export interface NewEmployee {
  name: string
  email: string
  designation: string
  branchId: string
  status?: ActiveStatus
  /** Add them as the Branch Manager of the branch instead of giving them a designation. */
  branchManager?: boolean
}

async function mockAddEmployee(input: NewEmployee): Promise<EmployeeRow> {
  await delay()
  const branch = branchStore.find((b) => b.id === input.branchId)
  if (input.branchManager) {
    // A Branch Manager takes the reserved level, and a branch can have only one.
    if (branch?.managerId) throw new OrgError('branch-has-manager', `${branch.name} already has a Branch Manager`)
  } else if (!placedDesignations(hierarchyStore).includes(input.designation)) {
    throw new OrgError('not-in-hierarchy', `${input.designation} is not in your hierarchy`)
  }
  const status = input.status ?? 'Active'
  const employee: Employee = {
    id: slug(input.name) || `emp-${employeeStore.length + 1}`,
    name: input.name,
    initials: initialsOf(input.name),
    email: input.email,
    designation: input.branchManager ? BRANCH_MANAGER_DESIGNATION : input.designation,
    branchId: input.branchId,
    status,
    lastActive: 'Invited · just now',
    openTickets: 0,
    shift: status === 'Active' ? 'In Shift' : null,
    returnAt: null,
  }
  // New people go to the top of the list.
  employeeStore = [employee, ...employeeStore]
  if (branch) {
    branch.staffCount += 1
    if (input.branchManager) branch.managerId = employee.id
  }
  return withLevel(employee)
}

export interface EmployeeChanges {
  name?: string
  email?: string
  designation?: string
  branchId?: string
  status?: ActiveStatus
  /** Needed to make someone Branch Manager of a branch that already has one. */
  replaceManager?: boolean
  /** Designation the replaced Branch Manager moves to. */
  previousManagerDesignation?: string
}

async function mockUpdateEmployee(id: string, changes: EmployeeChanges): Promise<EmployeeRow> {
  await delay()
  const employee = employeeStore.find((e) => e.id === id)
  if (!employee) throw new OrgError('not-found', 'Employee not found')

  const { replaceManager, previousManagerDesignation, ...fields } = changes
  const designation = fields.designation ?? employee.designation
  const branchId = fields.branchId ?? employee.branchId
  const wasManager = employee.designation === BRANCH_MANAGER_DESIGNATION

  if (designation === BRANCH_MANAGER_DESIGNATION) {
    const branch = branchStore.find((b) => b.id === branchId)
    if (branch && branch.managerId && branch.managerId !== id) {
      // One Branch Manager per branch: the current one must be replaced explicitly.
      if (!replaceManager) {
        throw new OrgError('branch-has-manager', `${branch.name} already has a Branch Manager`)
      }
      const previous = employeeStore.find((e) => e.id === branch.managerId)
      if (previous) previous.designation = previousManagerDesignation ?? ''
    }
    if (branch) branch.managerId = id
  } else {
    if (designation !== employee.designation && !placedDesignations(hierarchyStore).includes(designation)) {
      throw new OrgError('not-in-hierarchy', `${designation} is not in your hierarchy`)
    }
    // Stepping down from Branch Manager leaves the branch Unassigned.
    if (wasManager) {
      const branch = branchStore.find((b) => b.managerId === id)
      if (branch) branch.managerId = null
    }
  }

  if (fields.branchId && fields.branchId !== employee.branchId) {
    const from = branchStore.find((b) => b.id === employee.branchId)
    const to = branchStore.find((b) => b.id === fields.branchId)
    if (from) from.staffCount = Math.max(0, from.staffCount - 1)
    if (to) to.staffCount += 1
  }

  Object.assign(employee, fields)
  // An inactive account is never on shift; reactivating puts them back on shift.
  if (fields.status === 'Inactive') {
    employee.shift = null
    employee.returnAt = null
  } else if (fields.status === 'Active' && !employee.shift) {
    employee.shift = 'In Shift'
  }
  return withLevel(employee)
}

async function mockRemoveEmployee(id: string): Promise<void> {
  await delay()
  const employee = employeeStore.find((e) => e.id === id)
  if (!employee) throw new OrgError('not-found', 'Employee not found')
  employeeStore = employeeStore.filter((e) => e.id !== id)
  const branch = branchStore.find((b) => b.id === employee.branchId)
  if (branch) {
    branch.staffCount = Math.max(0, branch.staffCount - 1)
    if (branch.managerId === id) branch.managerId = null
  }
}


// ---- Real employees (org-service). A Branch Manager (the /branch area) has their own endpoints, which only ever
// see their own branch. VITE_ORG_MOCK=true keeps the sample data everywhere. ----

const realEmployees = () => !useMock
const inBranchArea = () => window.location.pathname.startsWith('/branch')
const employeesPath = () => (inBranchArea() ? '/api/v1/my-branch/employees' : '/api/v1/employees')

/** The branch the signed-in Branch Manager looks after. */
export async function getMyBranch(): Promise<{ id: string; name: string }> {
  if (!realEmployees()) return { id: 'colombo', name: 'Colombo Branch' }
  return orgGet<{ id: string; name: string }>('/api/v1/my-branch')
}

/** What org-service sends for an employee. */
type EmployeeView = Omit<EmployeeRow, 'lastActive' | 'returnAt'> & { lastActiveAt: string | null; createdAt: string }

function ago(iso: string): string {
  const minutes = Math.max(0, Math.floor((Date.now() - new Date(iso).getTime()) / 60_000))
  if (minutes < 1) return 'just now'
  if (minutes < 60) return `${minutes} min ago`
  if (minutes < 24 * 60) return `${Math.floor(minutes / 60)} h ago`
  if (minutes < 48 * 60) return 'yesterday'
  return new Date(iso).toLocaleDateString('en-GB', { day: 'numeric', month: 'short' })
}

/** "Now", "12 min ago", "Yesterday", or "Invited · 3 h ago" for someone who has not been seen yet. */
function lastActiveLabel(view: EmployeeView): string {
  if (!view.lastActiveAt) return `Invited · ${ago(view.createdAt)}`
  const text = ago(view.lastActiveAt)
  return text === 'just now' ? 'Now' : text.charAt(0).toUpperCase() + text.slice(1)
}

function toRow(view: EmployeeView): EmployeeRow {
  const { lastActiveAt, createdAt, ...rest } = view
  void lastActiveAt
  void createdAt
  return { ...rest, lastActive: lastActiveLabel(view), returnAt: null }
}

/** The screens show a rule the server refused as text in the panel, so every server answer becomes an OrgError. */
function asOrgError(error: unknown): never {
  if (error instanceof ApiError) {
    const { fieldErrors } = error
    if (fieldErrors.branchManager) throw new OrgError('branch-has-manager', fieldErrors.branchManager)
    if (fieldErrors.designation?.endsWith('is not in your hierarchy')) {
      throw new OrgError('not-in-hierarchy', fieldErrors.designation)
    }
    if (error.status === 404) throw new OrgError('not-found', 'Employee not found')
    throw new OrgError('invalid-input', Object.values(fieldErrors)[0] ?? error.message)
  }
  throw error
}

let realUnusedDesignations = 0

export const countUnusedDesignations = () => (realEmployees() ? realUnusedDesignations : mockCountUnusedDesignations())

export async function listEmployees(filter: EmployeeFilter = {}): Promise<EmployeeList> {
  if (!realEmployees()) return mockListEmployees(filter)
  const { search = '', branchId = 'All', designation = 'All', level = 'All', status = 'All', sort, page = 1, pageSize = 9 } = filter
  const query = new URLSearchParams({
    search,
    branchId,
    designation,
    level: String(level),
    status,
    page: String(page),
    pageSize: String(pageSize),
  })
  if (sort) {
    query.set('sort', sort.key)
    query.set('direction', sort.direction)
  }
  const result = await orgGet<Omit<EmployeeList, 'items' | 'needsDesignation'> & { items: EmployeeView[]; needsDesignation: EmployeeView[] }>(
    `${employeesPath()}?${query}`,
  )
  return { ...result, items: result.items.map(toRow), needsDesignation: result.needsDesignation.map(toRow) }
}

export async function getEmployee(id: string): Promise<EmployeeRow> {
  if (!realEmployees()) return mockGetEmployee(id)
  try {
    return toRow(await orgGet<EmployeeView>(`/api/v1/employees/${encodeURIComponent(id)}`))
  } catch (error) {
    return asOrgError(error)
  }
}

export async function getEmployeeProfile(id: string): Promise<EmployeeProfile> {
  if (!realEmployees()) return mockGetEmployeeProfile(id)
  try {
    const profile = await orgGet<{ employee: EmployeeView; slaMet: string; complaints: ProfileComplaint[] }>(
      `${employeesPath()}/${encodeURIComponent(id)}/profile`,
    )
    return { ...profile, employee: toRow(profile.employee) }
  } catch (error) {
    return asOrgError(error)
  }
}

export async function listBranchOptions(): Promise<BranchOption[]> {
  if (!realEmployees()) return mockListBranchOptions()
  return orgGet<BranchOption[]>('/api/v1/branch-options')
}

export async function listEligibleDesignations(): Promise<DesignationGroup[]> {
  if (!realEmployees()) return mockListEligibleDesignations()
  const result = await orgGet<{ groups: DesignationGroup[]; unusedCount: number }>(
    inBranchArea() ? '/api/v1/my-branch/designations' : '/api/v1/hierarchy/eligible',
  )
  realUnusedDesignations = result.unusedCount
  return result.groups
}

export async function addEmployee(input: NewEmployee): Promise<EmployeeRow> {
  if (!realEmployees()) return mockAddEmployee(input)
  try {
    // A Branch Manager sends no branch: org-service uses their own.
    const { name, email, designation, status } = input
    const body = inBranchArea() ? { name, email, designation, status } : input
    return toRow(await authedJson<EmployeeView>(ORG_API_URL, 'POST', employeesPath(), body))
  } catch (error) {
    return asOrgError(error)
  }
}

export async function updateEmployee(id: string, changes: EmployeeChanges): Promise<EmployeeRow> {
  if (!realEmployees()) return mockUpdateEmployee(id, changes)
  try {
    return toRow(await authedJson<EmployeeView>(ORG_API_URL, 'PATCH', `/api/v1/employees/${encodeURIComponent(id)}`, changes))
  } catch (error) {
    return asOrgError(error)
  }
}

export async function removeEmployee(id: string): Promise<void> {
  if (!realEmployees()) return mockRemoveEmployee(id)
  try {
    await authedJson<void>(ORG_API_URL, 'DELETE', `/api/v1/employees/${encodeURIComponent(id)}`)
  } catch (error) {
    return asOrgError(error)
  }
}

// ------------------------------------------------------------------ Shifts

function shiftEmployee(id: string) {
  const employee = employeeStore.find((e) => e.id === id)
  if (!employee) throw new OrgError('not-found', 'Employee not found')
  return employee
}

/** The Branch Manager approves a break: the employee goes On Break until they are marked back in shift. */
export async function approveBreak(id: string): Promise<EmployeeRow> {
  await delay(250)
  const employee = shiftEmployee(id)
  employee.shift = 'On Break'
  employee.returnAt = null
  return withLevel(employee)
}

/** Sets the expected return time of someone on break. They stay On Break until marked back. */
export async function scheduleReturn(id: string, returnAt: string): Promise<EmployeeRow> {
  await delay(250)
  const employee = shiftEmployee(id)
  employee.returnAt = returnAt
  return withLevel(employee)
}

/** Marks someone back in shift now. */
export async function backToShift(id: string): Promise<EmployeeRow> {
  await delay(250)
  const employee = shiftEmployee(id)
  employee.shift = 'In Shift'
  employee.returnAt = null
  return withLevel(employee)
}

// --------------------------------------------------------------- Hierarchy

export interface HierarchyCheck {
  label: string
  /** Green tick, red cross (blocks saving) or orange warning (does not block). */
  state: 'ok' | 'error' | 'warn'
}

export interface HierarchyValidation {
  checks: HierarchyCheck[]
  /** Number of red checks. Saving is blocked until it is 0. */
  issues: number
  valid: boolean
}

/** The "Check & save" list on Configure hierarchy. An invalid configuration can't be saved. */
export function validateHierarchy(draft: Hierarchy): HierarchyValidation {
  const ordinary = ordinaryLevels(draft)
  const n = ordinary.length
  const numbers = ordinary.map((l) => l.level).sort((x, y) => x - y)
  const hasLevelOne = numbers[0] === 1
  const noGaps = numbers.every((value, index) => value === index + 1)
  const placed = ordinary.flatMap((l) => l.designations)
  const eachOnce = new Set(placed).size === placed.length
  const total = placed.length + draft.unused.length
  const flagged = seedEmployeesWithoutLevel(draft)

  const checks: HierarchyCheck[] = [
    { label: 'Level 1 exists and is the lowest level', state: hasLevelOne ? 'ok' : 'error' },
    { label: n > 0 ? `Levels run 1 to ${n} with no gaps` : 'Levels run 1 to n with no gaps', state: noGaps ? 'ok' : 'error' },
    { label: `Branch Manager is Level ${n + 1} (n+1) · Tenant Admin is Level ${n + 2} (n+2)`, state: 'ok' },
  ]

  // Name and designation problems are listed per level, highest level first.
  const levelProblems: HierarchyCheck[] = []
  for (const level of [...ordinary].sort((x, y) => y.level - x.level)) {
    if (level.name.trim() === '') {
      levelProblems.push({ label: `Level ${level.level} needs a name`, state: 'error' })
    }
    if (level.designations.length === 0) {
      levelProblems.push({
        label: `Level ${level.level} has no designations — assign one or remove the level`,
        state: 'error',
      })
    }
  }
  if (levelProblems.length === 0) {
    checks.push(
      { label: 'Every level has a name and at least one designation', state: 'ok' },
      { label: `${placed.length} of ${total} designations in use · each on one level`, state: eachOnce ? 'ok' : 'error' },
    )
  } else {
    checks.push(...levelProblems)
  }

  // A warning, not a blocker: affected employees are flagged and left unchanged.
  checks.push({
    label:
      flagged > 0
        ? `${flagged} employee${flagged === 1 ? '' : 's'} will need a valid designation (flagged, not changed)`
        : 'No employee needs a new designation',
    state: flagged > 0 ? 'warn' : 'ok',
  })

  const issues = checks.filter((check) => check.state === 'error').length
  return { checks, issues, valid: issues === 0 }
}

/** Employees per designation, as last reported by org-service with the hierarchy. */
let realEmployeeCounts: Record<string, number> = {}

/** How many employees hold any of these designations. */
export function countEmployeesWith(designations: string[]): number {
  const counts = useMock ? employeesPerDesignation : realEmployeeCounts
  return designations.reduce((sum, name) => sum + (counts[name] ?? 0), 0)
}

function seedEmployeesWithoutLevel(draft: Hierarchy) {
  if (!useMock) {
    const inUse = new Set(ordinaryLevels(draft).flatMap((l) => l.designations))
    return Object.entries(realEmployeeCounts).reduce((sum, [name, count]) => (inUse.has(name) ? sum : sum + count), 0)
  }
  const placed = new Set([BRANCH_MANAGER_DESIGNATION, ...ordinaryLevels(draft).flatMap((l) => l.designations)])
  return employeeStore.filter((e) => !placed.has(e.designation)).length
}

async function mockGetHierarchy(): Promise<Hierarchy> {
  await delay()
  return structuredClone(hierarchyStore)
}

/**
 * Removing a level renumbers the ones above it, so levels always run 1..n.
 * Its designations either move to Level 1 (moveToLowest) or leave the hierarchy and become unused.
 */
export function removeLevel(draft: Hierarchy, level: number, moveToLowest = false): Hierarchy {
  const target = draft.levels.find((l) => l.level === level && !l.reserved)
  if (!target) throw new OrgError('invalid-hierarchy', 'Only ordinary levels above Level 1 can be removed')
  if (level === 1) throw new OrgError('invalid-hierarchy', 'Level 1 is required')

  const ordinary = ordinaryLevels(draft)
    .filter((l) => l.level !== level)
    .map((l): HierarchyLevel => ({
      ...l,
      level: l.level > level ? l.level - 1 : l.level,
      designations: moveToLowest && l.level === 1 ? [...l.designations, ...target.designations] : l.designations,
    }))
  return reserveTop(ordinary, moveToLowest ? draft.unused : [...draft.unused, ...target.designations])
}

/** Changes the name of an ordinary level. */
export function renameLevel(draft: Hierarchy, level: number, name: string): Hierarchy {
  return reserveTop(
    ordinaryLevels(draft).map((l) => (l.level === level ? { ...l, name } : l)),
    draft.unused,
  )
}

/** Adds an empty ordinary level on top of the current ones. */
export function addLevel(draft: Hierarchy, name = ''): Hierarchy {
  const ordinary = ordinaryLevels(draft)
  return reserveTop([...ordinary, { level: ordinary.length + 1, name, reserved: false, designations: [] }], draft.unused)
}

/** Moves a designation onto a level (or onto the unused list when level is null). One level per designation. */
export function assignDesignation(draft: Hierarchy, designation: string, level: number | null): Hierarchy {
  const ordinary = ordinaryLevels(draft).map((l) => ({
    ...l,
    designations: l.designations.filter((d) => d !== designation),
  }))
  const unused = draft.unused.filter((d) => d !== designation)
  if (level === null) return reserveTop(ordinary, [...unused, designation])
  return reserveTop(
    ordinary.map((l) => (l.level === level ? { ...l, designations: [...l.designations, designation] } : l)),
    unused,
  )
}

/** Rebuilds the full level list: ordinary levels plus Branch Manager (n+1) and Tenant Admin (n+2). */
function reserveTop(ordinary: HierarchyLevel[], unused: string[]): Hierarchy {
  const sorted = [...ordinary].sort((a, b) => b.level - a.level)
  const n = sorted.length
  return {
    levels: [
      { level: n + 2, name: 'Tenant Admin', reserved: true, designations: [] },
      { level: n + 1, name: 'Branch Manager', reserved: true, designations: [BRANCH_MANAGER_DESIGNATION] },
      ...sorted,
    ],
    unused,
  }
}

async function mockSaveHierarchy(draft: Hierarchy): Promise<Hierarchy> {
  await delay()
  const { valid } = validateHierarchy(draft)
  if (!valid) throw new OrgError('invalid-hierarchy', 'Invalid configurations can’t be saved')
  hierarchyStore = structuredClone(draft)
  return structuredClone(hierarchyStore)
}

// ---- Real hierarchy (org-service). VITE_ORG_MOCK=true keeps the sample data. ----
// Adding, renaming and removing levels and moving designations only change the draft in the browser (the pure
// functions above). The server stores the whole hierarchy when it is saved, and checks every rule again.

export async function getHierarchy(): Promise<Hierarchy> {
  if (useMock) return mockGetHierarchy()
  const { employeeCounts, ...hierarchy } = await orgGet<Hierarchy & { employeeCounts?: Record<string, number> }>('/api/v1/hierarchy')
  realEmployeeCounts = employeeCounts ?? {}
  return hierarchy
}

export async function saveHierarchy(draft: Hierarchy): Promise<Hierarchy> {
  if (useMock) return mockSaveHierarchy(draft)
  try {
    return await authedJson<Hierarchy>(ORG_API_URL, 'PUT', '/api/v1/hierarchy', draft)
  } catch (error) {
    if (error instanceof ApiError && error.status === 400) throw new OrgError('invalid-hierarchy', error.message)
    throw error
  }
}
