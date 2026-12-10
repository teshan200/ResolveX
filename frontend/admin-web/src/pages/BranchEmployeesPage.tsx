import { Eye, Plus } from 'lucide-react'
import { useCallback, useEffect, useRef, useState } from 'react'
import { useAuth } from '../auth/useAuth'
import {
  Avatar,
  Button,
  FilterChip,
  IconButton,
  PageHeader,
  Pagination,
  SearchField,
  Select,
  Table,
  Tag,
} from '../components/ui'
import type { Column } from '../components/ui'
import { BackToShiftCell, ShiftActionCell } from '../features/org/components/BreakControls'
import { BranchEmployeeDrawer } from '../features/org/components/BranchEmployeeDrawer'
import { EmployeeProfileDrawer } from '../features/org/components/EmployeeProfileDrawer'
import { LevelBadge } from '../features/org/components/LevelBadge'
import { ActiveStatusPill } from '../features/org/components/OrgStatus'
import { ShiftStatusChip } from '../features/org/components/ShiftStatusChip'
import { Toast } from '../features/org/components/Toast'
import { BRANCH_MANAGER_DESIGNATION } from '../features/org/mocks'
import {
  approveBreak,
  backToShift,
  countUnusedDesignations,
  getMyBranch,
  listEligibleDesignations,
  listEmployees,
  scheduleReturn,
} from '../services/orgService'
import type { DesignationGroup, EmployeeList, EmployeeRow } from '../services/orgService'

// Who is "You" in the sample data. With real data it is the person whose sign-in email matches.
const CURRENT_USER_ID = 'ayesha'
const PAGE_SIZE = 8
// Order the employees are listed in on this screen.
const DISPLAY_ORDER = ['ayesha', 'kavinda', 'nimal', 'ravi', 'dinesh', 'namal', 'amali', 'chathura']

type StatusFilter = 'All' | 'Active' | 'Inactive'

const STATUS_FILTERS: { label: StatusFilter; count: keyof EmployeeList['counts'] }[] = [
  { label: 'All', count: 'all' },
  { label: 'Active', count: 'active' },
  { label: 'Inactive', count: 'inactive' },
]

interface ToastState {
  message: string
  placement: 'top' | 'bottom'
}

export function BranchEmployeesPage() {
  const auth = useAuth()
  const myEmail = auth.status === 'ready' ? auth.me.email?.toLowerCase() : undefined
  const [branch, setBranch] = useState<{ id: string; name: string } | null>(null)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [list, setList] = useState<EmployeeList | null>(null)
  const [groups, setGroups] = useState<DesignationGroup[]>([])
  const [search, setSearch] = useState('')
  const [designation, setDesignation] = useState('Designation: All')
  const [status, setStatus] = useState<StatusFilter>('All')
  const [page, setPage] = useState(1)
  const [adding, setAdding] = useState(false)
  const [viewing, setViewing] = useState<string | null>(null)
  const [toast, setToast] = useState<ToastState | null>(null)
  const [highlight, setHighlight] = useState<string | null>(null)
  const timers = useRef<number[]>([])

  const branchId = branch?.id
  const branchName = branch?.name ?? 'your branch'

  useEffect(() => {
    getMyBranch()
      .then(setBranch)
      .catch((error: Error) => setLoadError(error.message))
  }, [])

  const loadList = useCallback(() => {
    if (!branchId) return
    listEmployees({
      search,
      branchId,
      designation: designation === 'Designation: All' ? 'All' : designation.replace('Designation: ', ''),
      status,
      order: DISPLAY_ORDER,
      page,
      // The person who was just added is shown on top as an extra row.
      pageSize: PAGE_SIZE + (highlight ? 1 : 0),
    })
      .then(setList)
      .catch((error: Error) => setLoadError(error.message))
  }, [branchId, search, designation, status, page, highlight])

  const loadDesignations = useCallback(() => {
    listEligibleDesignations()
      .then(setGroups)
      .catch((error: Error) => setLoadError(error.message))
  }, [])

  useEffect(() => {
    loadList()
  }, [loadList])

  useEffect(() => {
    loadDesignations()
  }, [loadDesignations])

  useEffect(() => {
    const pending = timers.current
    return () => pending.forEach((id) => window.clearTimeout(id))
  }, [])

  const closeAdd = useCallback(() => setAdding(false), [])
  const closeProfile = useCallback(() => setViewing(null), [])

  const showToast = (next: ToastState) => {
    setToast(next)
    timers.current.push(window.setTimeout(() => setToast(null), 4000))
  }

  const added = (employee: EmployeeRow) => {
    showToast({
      message: `${employee.name} added to ${branchName} · ${employee.designation} · Level ${employee.level}`,
      placement: 'top',
    })
    setHighlight(employee.id)
    timers.current.push(window.setTimeout(() => setHighlight(null), 6000))
  }

  const approve = async (employee: EmployeeRow) => {
    try {
      await approveBreak(employee.id)
    } catch {
      // Breaks are not stored by the backend yet.
      showToast({ message: 'Break tracking isn’t available yet', placement: 'bottom' })
      return
    }
    loadList()
    showToast({ message: `Break approved for ${employee.name} · set an expected return`, placement: 'bottom' })
  }

  const schedule = async (employee: EmployeeRow, returnAt: string) => {
    await scheduleReturn(employee.id, returnAt)
    loadList()
    showToast({
      message: `Return set for ${returnAt} · ${employee.name.split(' ')[0]} stays On Break`,
      placement: 'bottom',
    })
  }

  const markBack = async (employee: EmployeeRow) => {
    await backToShift(employee.id)
    loadList()
  }

  const resetPage = <T,>(set: (value: T) => void) => (value: T) => {
    set(value)
    setPage(1)
  }

  const isManager = (employee: EmployeeRow) => employee.designation === BRANCH_MANAGER_DESIGNATION

  const columns: Column<EmployeeRow>[] = [
    {
      key: 'employee',
      header: 'Employee',
      width: 188,
      render: (employee) => (
        <>
          <Avatar initials={employee.initials} size="sm" />
          <span className="flex min-w-0 flex-col">
            <span className="truncate text-sm leading-5 font-semibold">{employee.name}</span>
            <span className="truncate text-xs leading-4 text-content-tertiary">{employee.email}</span>
          </span>
          {(employee.id === CURRENT_USER_ID || employee.email.toLowerCase() === myEmail) && (
            <span className="ml-auto flex">
              <Tag tone="brand">You</Tag>
            </span>
          )}
        </>
      ),
    },
    {
      key: 'designation',
      header: 'Designation',
      width: 126,
      render: (employee) => <span className="truncate text-[13px] leading-4.5">{employee.designation}</span>,
    },
    {
      key: 'level',
      header: 'Level',
      width: 142,
      render: (employee) => <LevelBadge level={employee.level} reserved={isManager(employee)} />,
    },
    {
      key: 'status',
      header: 'Status',
      width: 102,
      render: (employee) => <ActiveStatusPill status={employee.status} />,
    },
    {
      key: 'shiftStatus',
      header: 'Shift Status',
      width: 100,
      render: (employee) => <ShiftStatusChip shift={employee.shift} />,
    },
    {
      key: 'shiftAction',
      header: 'Shift Action',
      width: 140,
      render: (employee) => (
        <ShiftActionCell employee={employee} isManager={isManager(employee)} onApprove={approve} />
      ),
    },
    {
      key: 'backToShift',
      header: 'Back to Shift',
      width: 170,
      render: (employee) => (
        <BackToShiftCell
          employee={employee}
          isManager={isManager(employee)}
          onSchedule={schedule}
          onBack={markBack}
        />
      ),
    },
    {
      key: 'openTickets',
      header: 'Open tickets',
      width: 98,
      render: (employee) => (
        <span className="text-[13px] leading-4.5">{isManager(employee) ? '—' : employee.openTickets}</span>
      ),
    },
    {
      key: 'view',
      header: '',
      width: 44,
      render: (employee) => (
        <IconButton icon={Eye} label={`View ${employee.name}`} size="sm" onClick={() => setViewing(employee.id)} />
      ),
    },
  ]

  const rows = list?.items ?? []
  const start = (page - 1) * PAGE_SIZE + 1
  const total = list?.total ?? 0
  const summary = rows.length
    ? `Showing ${start}–${start + rows.length - 1} of ${total} ${branchName} employees`
    : 'No employees to show'

  const designationOptions = [
    'Designation: All',
    ...[BRANCH_MANAGER_DESIGNATION, ...groups.flatMap((group) => group.designations)].map(
      (name) => `Designation: ${name}`,
    ),
  ]

  return (
    <div className="flex flex-col gap-13.5">
      <PageHeader
        title="Employees"
        description={`People at ${branchName}. You can add employees to this branch only.`}
        actions={
          <Button className="font-semibold!" disabled={!branch} onClick={() => setAdding(true)}>
            <Plus size={18} />
            Add employee
          </Button>
        }
      />

      <div className="flex items-center gap-3">
        <SearchField
          className="w-65"
          placeholder="Search name or email…"
          value={search}
          onChange={(event) => resetPage(setSearch)(event.target.value)}
        />
        <div className="w-52.5">
          <Select
            aria-label="Filter by designation"
            options={designationOptions}
            value={designation}
            onChange={(event) => resetPage(setDesignation)(event.target.value)}
          />
        </div>
        <div className="ml-auto flex gap-2">
          {STATUS_FILTERS.map((filter) => (
            <FilterChip
              key={filter.label}
              label={filter.label}
              count={list?.counts[filter.count] ?? 0}
              selected={status === filter.label}
              onClick={() => resetPage(setStatus)(filter.label)}
            />
          ))}
        </div>
      </div>

      <div className="overflow-hidden rounded-xl border border-line bg-surface">
        <Table
          columns={columns}
          rows={rows}
          rowKey={(employee) => employee.id}
          rowHeight={60}
          density="compact"
          rowClassName={(employee) => (employee.id === highlight ? 'bg-success-bg' : undefined)}
          empty={
            <p className="px-4 py-10 text-center text-sm leading-5 text-content-secondary">
              {loadError ?? (list ? 'No employees match these filters.' : 'Loading employees…')}
            </p>
          }
        />
        <div className="px-5 py-3">
          <Pagination summary={summary} page={page} pageCount={list?.pageCount ?? 1} onPageChange={setPage} />
        </div>
      </div>

      {adding && branch && (
        <BranchEmployeeDrawer
          branch={branch}
          groups={groups}
          unusedCount={countUnusedDesignations()}
          onClose={closeAdd}
          onAdded={added}
        />
      )}
      {viewing && <EmployeeProfileDrawer employeeId={viewing} onClose={closeProfile} />}
      <Toast message={toast?.message ?? null} placement={toast?.placement} />
    </div>
  )
}
