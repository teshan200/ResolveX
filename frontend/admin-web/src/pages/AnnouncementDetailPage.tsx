import { ArrowLeft, CalendarClock, CircleAlert, Eye, Mail, Pencil, RotateCw, Send, Trash2, Users } from 'lucide-react'
import { useEffect, useMemo, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { Button, FilterChip, KpiCard, Modal, Panel, PanelRow, Table, Tag } from '../components/ui'
import type { Column } from '../components/ui'
import { AnnouncementPreview } from '../features/announcements/AnnouncementPreview'
import { AnnouncementStatusPill, DeliveryStatusPill } from '../features/announcements/AnnouncementPills'
import {
  DELIVERY_STATUSES,
  audienceLabel,
  channelLabel,
  deliveryStats,
  kindTone,
} from '../features/announcements/announcementMeta'
import { formatDateTime } from '../features/platform/format'
import { useBreadcrumb } from '../layout/breadcrumb'
import { deleteAnnouncement, getAnnouncement, resendFailed } from '../services/announcementService'
import type { Announcement, AnnouncementDelivery, DeliveryStatus } from '../types/announcement'

type Filter = 'All' | DeliveryStatus

const columns: Column<AnnouncementDelivery>[] = [
  {
    key: 'company',
    header: 'Company',
    render: (row) => (
      <span className="flex min-w-0 flex-col">
        <Link
          to={`/super-admin/companies/${row.companyId}`}
          className="truncate text-sm leading-5 font-medium text-content-link hover:underline"
        >
          {row.companyName}
        </Link>
        <span className="truncate text-xs leading-4 text-content-tertiary">{row.adminEmail}</span>
      </span>
    ),
  },
  {
    key: 'channel',
    header: 'Channel',
    width: 110,
    render: (row) => <Tag tone={row.channel === 'Email' ? 'info' : 'neutral'}>{row.channel}</Tag>,
  },
  {
    key: 'status',
    header: 'Status',
    width: 120,
    render: (row) => <DeliveryStatusPill status={row.status} />,
  },
  {
    key: 'at',
    header: 'Time',
    width: 180,
    render: (row) => (
      <span className="truncate text-[13px] leading-4.5 text-content-secondary">
        {row.at ? formatDateTime(row.at) : '—'}
      </span>
    ),
  },
  {
    key: 'reason',
    header: 'Note',
    width: 230,
    render: (row) => (
      <span className="truncate text-[13px] leading-4.5 text-danger-fg">{row.reason ?? ''}</span>
    ),
  },
]

export function AnnouncementDetailPage() {
  const { announcementId = '' } = useParams()
  const navigate = useNavigate()
  // undefined while loading, null when it does not exist.
  const [item, setItem] = useState<Announcement | null | undefined>()
  const [filter, setFilter] = useState<Filter>('All')
  const [resending, setResending] = useState(false)
  const [deleting, setDeleting] = useState(false)
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    getAnnouncement(announcementId).then((result) => setItem(result ? { ...result } : null))
  }, [announcementId])

  useBreadcrumb(item ? ['Announcements', item.title] : null)

  const rows = useMemo(
    () => (item?.deliveries ?? []).filter((row) => filter === 'All' || row.status === filter),
    [item, filter],
  )

  if (item === undefined) {
    return <p className="text-sm leading-5 text-content-secondary">Loading announcement…</p>
  }

  if (item === null) {
    return (
      <div className="flex flex-col items-start gap-3">
        <h1 className="text-2xl leading-8 font-semibold">Announcement not found</h1>
        <Link
          to="/super-admin/announcements"
          className="text-[13px] leading-4.5 font-semibold text-content-link hover:underline"
        >
          Back to all announcements
        </Link>
      </div>
    )
  }

  const stats = deliveryStats(item)
  const sent = item.status === 'Sent'

  const handleResend = async () => {
    setResending(true)
    const updated = await resendFailed(item.id)
    setResending(false)
    if (updated) setItem({ ...updated })
  }

  const handleDelete = async () => {
    setBusy(true)
    await deleteAnnouncement(item.id)
    navigate('/super-admin/announcements')
  }

  return (
    <div className="flex flex-col gap-6">
      <div className="flex items-center gap-4">
        <div className="flex min-w-0 flex-1 flex-col gap-1">
          <Link
            to="/super-admin/announcements"
            className="flex w-fit items-center gap-1.5 text-[13px] leading-4.5 font-semibold text-content-link hover:underline"
          >
            <ArrowLeft size={14} />
            All announcements
          </Link>
          <div className="flex items-center gap-3">
            <h1 className="truncate text-2xl leading-8 font-semibold tracking-[-0.12px]">{item.title}</h1>
            <AnnouncementStatusPill status={item.status} />
            <Tag tone={kindTone[item.kind]}>{item.kind}</Tag>
          </div>
          <p className="text-sm leading-5 text-content-secondary">
            {sent
              ? `Sent ${formatDateTime(item.sendAt ?? item.createdAt)} · ${channelLabel(item)} · ${audienceLabel(item.audience)}`
              : item.status === 'Scheduled'
                ? `Will be sent ${formatDateTime(item.sendAt ?? item.createdAt)} · ${channelLabel(item)} · ${audienceLabel(item.audience)}`
                : `Draft saved ${formatDateTime(item.createdAt)}`}
          </p>
        </div>
        <div className="flex shrink-0 gap-3">
          {!sent && (
            <Link to={`/super-admin/announcements/${item.id}/edit`}>
              <span className="flex h-10 items-center gap-2 rounded-md border border-line bg-surface px-4 text-sm leading-5 font-semibold hover:bg-muted">
                <Pencil size={18} />
                Edit
              </span>
            </Link>
          )}
          {stats.failed > 0 && (
            <Button variant="outline" className="font-semibold!" loading={resending} onClick={handleResend}>
              <RotateCw size={18} />
              Resend {stats.failed} failed
            </Button>
          )}
          <Button variant="destructive" className="font-semibold!" onClick={() => setDeleting(true)}>
            <Trash2 size={18} />
            Delete
          </Button>
        </div>
      </div>

      {sent ? (
        <div className="grid grid-cols-4 items-start gap-4">
          <KpiCard label="Companies reached" value={String(stats.companies)} icon={Users} />
          <KpiCard label="Delivered" value={`${stats.delivered} / ${stats.total}`} icon={Send} />
          <KpiCard label="Opened" value={String(stats.opened)} icon={Eye} />
          <KpiCard
            label="Failed"
            value={String(stats.failed)}
            icon={CircleAlert}
            iconClassName={stats.failed ? 'text-danger-fg' : 'text-brand'}
          />
        </div>
      ) : (
        <div className="flex items-start gap-3 rounded-lg border border-line bg-surface px-4 py-3">
          <CalendarClock size={20} className="mt-0.5 shrink-0 text-brand" />
          <div className="flex flex-col gap-0.5">
            <p className="text-sm leading-5 font-semibold">
              {item.status === 'Scheduled' ? 'Waiting to be sent' : 'Not sent yet'}
            </p>
            <p className="text-[13px] leading-4.5 text-content-secondary">
              The delivery report appears here after it goes out.
            </p>
          </div>
        </div>
      )}

      <div className="flex flex-col gap-6">
        {sent ? (
          <Panel
            title="Delivery report"
            description="One row for every company and channel."
            icon={Mail}
            flush
          >
            <div className="flex flex-wrap gap-2 border-b border-line-subtle px-5 py-3">
              {(['All', ...DELIVERY_STATUSES] as Filter[]).map((name) => (
                <FilterChip
                  key={name}
                  label={name}
                  count={
                    name === 'All'
                      ? item.deliveries.length
                      : item.deliveries.filter((row) => row.status === name).length
                  }
                  selected={filter === name}
                  onClick={() => setFilter(name)}
                />
              ))}
            </div>
            <Table
              columns={columns}
              rows={rows}
              rowKey={(row) => `${row.companyId}-${row.channel}`}
              empty={
                <p className="px-4 py-10 text-center text-sm leading-5 text-content-secondary">
                  No deliveries with this status.
                </p>
              }
            />
          </Panel>
        ) : (
          <Panel title="Audience" icon={Users}>
            <PanelRow label="Who receives it">{audienceLabel(item.audience)}</PanelRow>
            <PanelRow label="Delivered as">{channelLabel(item)}</PanelRow>
          </Panel>
        )}

        <Panel title="Message" description="What companies saw" icon={Mail}>
          <div className="max-w-xl">
            <AnnouncementPreview data={item} />
          </div>
          {item.imageName && (
            <p className="text-xs leading-4 text-content-tertiary">Picture: {item.imageName}</p>
          )}
        </Panel>
      </div>

      <Modal
        open={deleting}
        title="Delete this announcement?"
        onClose={() => setDeleting(false)}
        footer={
          <>
            <Button variant="outline" className="font-semibold!" onClick={() => setDeleting(false)}>
              Cancel
            </Button>
            <Button variant="destructive" className="font-semibold!" loading={busy} onClick={handleDelete}>
              Delete
            </Button>
          </>
        }
      >
        <p className="text-sm leading-5 text-content-secondary">
          The announcement and its delivery report are removed.
          {sent ? ' Companies that already received it still have their copy.' : ''} This cannot be undone.
        </p>
      </Modal>
    </div>
  )
}
