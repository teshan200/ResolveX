import { ArrowLeft, CalendarClock, Pause, Pencil, Play, Trash2, UsersRound, Wallet } from 'lucide-react'
import { useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { Button, KpiCard, Panel, ProgressBar, Table, Tag } from '../components/ui'
import type { Column } from '../components/ui'
import { CouponFormDrawer } from '../features/coupons/CouponFormDrawer'
import { CouponStatusPill } from '../features/coupons/CouponStatusPill'
import { DeleteCouponModal } from '../features/coupons/DeleteCouponModal'
import { couponStatus, discountLabel } from '../features/coupons/couponStatus'
import { formatDate, formatDateTime, formatLkr } from '../features/platform/format'
import { useBreadcrumb } from '../layout/breadcrumb'
import { deleteCoupon, getCoupon, setCouponPaused } from '../services/couponService'
import type { Coupon, CouponRedemption } from '../types/coupon'

const columns: Column<CouponRedemption>[] = [
  {
    key: 'company',
    header: 'Company',
    render: (item) => (
      <span className="flex min-w-0 flex-col">
        <Link
          to={`/super-admin/companies/${item.companyId}`}
          className="truncate text-sm leading-5 font-medium text-content-link hover:underline"
        >
          {item.companyName}
        </Link>
        <span className="truncate text-xs leading-4 text-content-tertiary">{item.adminEmail}</span>
      </span>
    ),
  },
  {
    key: 'when',
    header: 'Used on',
    width: 190,
    render: (item) => <span className="text-[13px] leading-4.5">{formatDateTime(item.usedAt)}</span>,
  },
  {
    key: 'kind',
    header: 'Was',
    width: 110,
    render: (item) => <Tag tone={item.tenantKind === 'New' ? 'brand' : 'info'}>{item.tenantKind} tenant</Tag>,
  },
  {
    key: 'plan',
    header: 'Plan',
    width: 120,
    render: (item) => <span className="text-[13px] leading-4.5 text-content-secondary">{item.plan}</span>,
  },
  {
    key: 'discount',
    header: 'Discount',
    width: 130,
    render: (item) => <span className="font-mono text-xs leading-4 font-medium">{formatLkr(item.discountAmount)}</span>,
  },
  {
    key: 'invoice',
    header: 'Invoice',
    width: 120,
    render: (item) => <span className="font-mono text-xs leading-4 text-content-secondary">{item.invoiceRef}</span>,
  },
]

export function CouponDetailPage() {
  const { couponId = '' } = useParams()
  const navigate = useNavigate()
  // undefined while loading, null when the coupon does not exist.
  const [coupon, setCoupon] = useState<Coupon | null | undefined>()
  const [editing, setEditing] = useState(false)
  const [deleting, setDeleting] = useState(false)
  const [error, setError] = useState('')

  const load = () => getCoupon(couponId).then((result) => setCoupon(result ?? null))

  useEffect(() => {
    getCoupon(couponId)
      .then((result) => setCoupon(result ?? null))
      .catch((failure: Error) => setError(failure.message))
  }, [couponId])

  useBreadcrumb(coupon ? ['Coupons', coupon.code] : null)

  if (coupon === undefined) {
    return <p className="text-sm leading-5 text-content-secondary">{error || 'Loading coupon…'}</p>
  }

  if (coupon === null) {
    return (
      <div className="flex flex-col items-start gap-3">
        <h1 className="text-2xl leading-8 font-semibold">Coupon not found</h1>
        <Link
          to="/super-admin/coupons"
          className="text-[13px] leading-4.5 font-semibold text-content-link hover:underline"
        >
          Back to all coupons
        </Link>
      </div>
    )
  }

  const status = couponStatus(coupon)
  const given = coupon.redemptions.reduce((sum, item) => sum + item.discountAmount, 0)
  const used = coupon.redemptions.length
  const sorted = [...coupon.redemptions].sort((a, b) => b.usedAt.localeCompare(a.usedAt))

  const togglePaused = async () => {
    try {
      await setCouponPaused(coupon.id, !coupon.paused)
      await load()
      setError('')
    } catch (failure) {
      setError((failure as Error).message)
    }
  }

  return (
    <div className="flex flex-col gap-6">
      <div className="flex items-center gap-4">
        <div className="flex min-w-0 flex-1 flex-col gap-1">
          <Link
            to="/super-admin/coupons"
            className="flex w-fit items-center gap-1.5 text-[13px] leading-4.5 font-semibold text-content-link hover:underline"
          >
            <ArrowLeft size={14} />
            All coupons
          </Link>
          <div className="flex items-center gap-3">
            <h1 className="font-mono text-2xl leading-8 font-semibold tracking-[-0.12px]">{coupon.code}</h1>
            <CouponStatusPill status={status} />
            <Tag tone="brand">{discountLabel(coupon)}</Tag>
          </div>
          <p className="text-sm leading-5 text-content-secondary">{coupon.description}</p>
        </div>
        <div className="flex shrink-0 gap-3">
          <Button variant="outline" className="font-semibold!" onClick={() => setEditing(true)}>
            <Pencil size={18} />
            Edit
          </Button>
          <Button variant="outline" className="font-semibold!" onClick={togglePaused}>
            {coupon.paused ? <Play size={18} /> : <Pause size={18} />}
            {coupon.paused ? 'Resume' : 'Pause'}
          </Button>
          <Button variant="destructive" className="font-semibold!" onClick={() => setDeleting(true)}>
            <Trash2 size={18} />
            Delete
          </Button>
        </div>
      </div>

      {error && (
        <p role="alert" className="text-sm leading-5 text-danger-fg">
          {error}
        </p>
      )}

      {status === 'Paused' && (
        <div
          role="status"
          className="flex items-start gap-3 rounded-lg border border-warning-border bg-warning-bg px-4 py-3"
        >
          <Pause size={20} className="shrink-0 text-warning-fg" />
          <div className="flex flex-col gap-0.5">
            <p className="text-sm leading-5 font-semibold text-warning-fg">This coupon is paused</p>
            <p className="text-[13px] leading-4.5 text-content-secondary">
              Companies who enter the code are told it is not valid. Resume it to accept it again.
            </p>
          </div>
        </div>
      )}

      <div className="grid grid-cols-3 items-start gap-4">
        <KpiCard
          label="Tenants who used it"
          value={coupon.maxTenants === null ? String(used) : `${used} / ${coupon.maxTenants}`}
          icon={UsersRound}
        />
        <KpiCard label="Discount given" value={formatLkr(given)} icon={Wallet} />
        <KpiCard
          label="Expires"
          value={coupon.expiresAt ? formatDate(coupon.expiresAt) : 'Never'}
          icon={CalendarClock}
        />
      </div>

      <Panel title="Settings" icon={Pencil}>
        <dl className="grid grid-cols-2 gap-x-8 gap-y-4 md:grid-cols-4">
          {[
            ['Discount', discountLabel(coupon)],
            ['Who can use it', coupon.audience],
            ['Expiry', coupon.expiresAt ? formatDate(coupon.expiresAt) : 'Never'],
            ['Tenant limit', coupon.maxTenants === null ? 'No limit' : `${used} of ${coupon.maxTenants} used`],
          ].map(([label, value]) => (
            <div key={label} className="flex flex-col gap-0.5">
              <dt className="text-xs leading-4 text-content-tertiary">{label}</dt>
              <dd className="text-sm leading-5 font-semibold">{value}</dd>
            </div>
          ))}
        </dl>
        {coupon.maxTenants !== null && <ProgressBar percent={(used / coupon.maxTenants) * 100} label="Coupon usage" />}
        <p className="text-xs leading-4 text-content-tertiary">Created {formatDate(coupon.createdAt)}</p>
      </Panel>

      <Panel
        title="Who used this coupon"
        description="Every company that redeemed it, newest first."
        icon={UsersRound}
        flush
      >
        <Table
          columns={columns}
          rows={sorted}
          rowKey={(item) => item.id}
          empty={
            <p className="px-4 py-10 text-center text-sm leading-5 text-content-secondary">
              Nobody has used this coupon yet.
            </p>
          }
        />
      </Panel>

      <CouponFormDrawer
        open={editing}
        coupon={coupon}
        onClose={() => setEditing(false)}
        onSaved={async () => {
          setEditing(false)
          await load()
        }}
      />
      <DeleteCouponModal
        coupon={deleting ? coupon : null}
        onClose={() => setDeleting(false)}
        onConfirm={async () => {
          await deleteCoupon(coupon.id)
          navigate('/super-admin/coupons')
        }}
      />
    </div>
  )
}
