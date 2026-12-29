import { CalendarClock, FilePen, Pencil, Plus, Send, Trash2 } from 'lucide-react'
import { useEffect, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  Button,
  FilterChip,
  IconButton,
  KpiCard,
  Modal,
  PageHeader,
  SearchField,
  Table,
  Tag,
} from '../components/ui'
import type { Column } from '../components/ui'
import { AnnouncementStatusPill } from '../features/announcements/AnnouncementPills'
import {
  audienceLabel,
  channelLabel,
  deliveryStats,
  kindTone,
  STATUSES,
} from '../features/announcements/announcementMeta'
import { formatDateTime } from '../features/platform/format'
import { deleteAnnouncement, listAnnouncements } from '../services/announcementService'
import type { Announcement, AnnouncementStatus } from '../types/announcement'

type StatusFilter = 'All' | AnnouncementStatus

const FILTERS: StatusFilter[] = ['All', ...STATUSES]

export function AnnouncementsPage() {
  const [items, setItems] = useState<Announcement[] | null>(null)
  const [search, setSearch] = useState('')
  const [filter, setFilter] = useState<StatusFilter>('All')
  const [deleting, setDeleting] = useState<Announcement | null>(null)
  const [busy, setBusy] = useState(false)

  const load = () => listAnnouncements().then((list) => setItems([...list]))

  useEffect(() => {
    load()
  }, [])

  const count = (status: StatusFilter) =>
    (items ?? []).filter((item) => status === 'All' || item.status === status).length

  const rows = useMemo(() => {
    const query = search.trim().toLowerCase()
    return (items ?? []).filter(
      (item) =>
        (filter === 'All' || item.status === filter) &&
        (!query || [item.title, item.kind].some((value) => value.toLowerCase().includes(query))),
    )
  }, [items, search, filter])

  const confirmDelete = async () => {
    if (!deleting) return
    setBusy(true)
    await deleteAnnouncement(deleting.id)
    setBusy(false)
    setDeleting(null)
    await load()
  }

  const columns: Column<Announcement>[] = [
    {
      key: 'title',
      header: 'Announcement',
      render: (item) => (
        <span className="flex min-w-0 flex-col gap-0.5">
          <Link
            to={`/super-admin/announcements/${item.id}`}
            className="truncate text-sm leading-5 font-medium text-content-link hover:underline"
          >
            {item.title}
          </Link>
          <span className="flex items-center gap-2">
            <Tag tone={kindTone[item.kind]}>{item.kind}</Tag>
            <span className="truncate text-xs leading-4 text-content-tertiary">{channelLabel(item)}</span>
          </span>
        </span>
      ),
    },
    {
      key: 'audience',
      header: 'To',
      width: 170,
      render: (item) => (
        <span className="truncate text-[13px] leading-4.5 text-content-secondary">{audienceLabel(item.audience)}</span>
      ),
    },
    {
      key: 'status',
      header: 'Status',
      width: 120,
      render: (item) => <AnnouncementStatusPill status={item.status} />,
    },
    {
      key: 'delivery',
      header: 'Delivery',
      width: 190,
      render: (item) => {
        if (item.status !== 'Sent') {
          return <span className="text-[13px] leading-4.5 text-content-tertiary">Not sent yet</span>
        }
        const stats = deliveryStats(item)
        return (
          <span className="flex flex-col text-[13px] leading-4.5">
            <span>
              {stats.delivered} of {stats.total} delivered
            </span>
            <span className={stats.failed ? 'text-danger-fg' : 'text-content-tertiary'}>
              {stats.failed ? `${stats.failed} failed` : `${stats.opened} opened`}
            </span>
          </span>
        )
      },
    },
    {
      key: 'when',
      header: 'Date',
      width: 170,
      render: (item) => (
        <span className="truncate text-[13px] leading-4.5 text-content-secondary">
          {formatDateTime(item.sendAt ?? item.createdAt)}
        </span>
      ),
    },
    {
      key: 'actions',
      header: 'Actions',
      width: 110,
      render: (item) => (
        <span className="flex items-center justify-end gap-1">
          {item.status !== 'Sent' && (
            <Link to={`/super-admin/announcements/${item.id}/edit`} aria-label={`Edit ${item.title}`}>
              <span className="flex size-8 items-center justify-center rounded-md text-content-tertiary hover:bg-muted">
                <Pencil size={16} />
              </span>
            </Link>
          )}
          <IconButton
            icon={Trash2}
            size="sm"
            label={`Delete ${item.title}`}
            className="hover:text-danger-fg"
            onClick={() => setDeleting(item)}
          />
        </span>
      ),
    },
  ]

  return (
    <div className="flex flex-col gap-6">
      <PageHeader
        title="Announcements"
        description="Send promotions, maintenance notices and news to companies, and see who received them."
        actions={
          <Link to="/super-admin/announcements/new">
            <span className="flex h-10 items-center gap-2 rounded-md bg-brand px-4 text-sm leading-5 font-semibold text-on-brand hover:bg-brand-hover">
              <Plus size={18} />
              New announcement
            </span>
          </Link>
        }
      />

      <div className="grid grid-cols-3 items-start gap-4">
        <KpiCard label="Sent" value={String(count('Sent'))} icon={Send} />
        <KpiCard label="Scheduled" value={String(count('Scheduled'))} icon={CalendarClock} />
        <KpiCard label="Drafts" value={String(count('Draft'))} icon={FilePen} />
      </div>

      <div className="flex flex-wrap items-center gap-3">
        <SearchField
          className="w-65"
          placeholder="Search title or type…"
          value={search}
          onChange={(event) => setSearch(event.target.value)}
        />
        {FILTERS.map((name) => (
          <FilterChip
            key={name}
            label={name}
            count={items ? count(name) : undefined}
            selected={filter === name}
            onClick={() => setFilter(name)}
          />
        ))}
      </div>

      <div className="overflow-hidden rounded-xl border border-line bg-surface">
        <Table
          columns={columns}
          rows={rows}
          rowKey={(item) => item.id}
          rowHeight={64}
          empty={
            <p className="px-4 py-10 text-center text-sm leading-5 text-content-secondary">
              {items === null
                ? 'Loading announcements…'
                : items.length === 0
                  ? 'No announcements yet. Write the first one.'
                  : 'No announcements match this search.'}
            </p>
          }
        />
      </div>

      <Modal
        open={deleting !== null}
        title="Delete this announcement?"
        onClose={() => setDeleting(null)}
        footer={
          <>
            <Button variant="outline" className="font-semibold!" onClick={() => setDeleting(null)}>
              Cancel
            </Button>
            <Button variant="destructive" className="font-semibold!" loading={busy} onClick={confirmDelete}>
              Delete
            </Button>
          </>
        }
      >
        <p className="text-sm leading-5 text-content-secondary">
          “{deleting?.title}” and its delivery report are removed.
          {deleting?.status === 'Sent'
            ? ' Companies that already received it still have their copy.'
            : deleting?.status === 'Scheduled'
              ? ' It will not be sent.'
              : ''}{' '}
          This cannot be undone.
        </p>
      </Modal>
    </div>
  )
}
