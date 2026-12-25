import { Copy, Pause, Pencil, Play, Plus, Tag as TagIcon, Trash2, UsersRound, Wallet } from 'lucide-react'
import { useEffect, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  Button,
  FilterChip,
  IconButton,
  KpiCard,
  PageHeader,
  ProgressBar,
  SearchField,
  Table,
  Tag,
} from '../components/ui'
import type { Column } from '../components/ui'
import { CouponFormDrawer } from '../features/coupons/CouponFormDrawer'
import { CouponStatusPill } from '../features/coupons/CouponStatusPill'
import { DeleteCouponModal } from '../features/coupons/DeleteCouponModal'
import { couponStatus, discountLabel } from '../features/coupons/couponStatus'
import { formatDate, formatLkr } from '../features/platform/format'
import { deleteCoupon, listCoupons, setCouponPaused } from '../services/couponService'
import type { Coupon, CouponStatus } from '../types/coupon'

type StatusFilter = 'All' | CouponStatus

const FILTERS: StatusFilter[] = ['All', 'Active', 'Paused', 'Expired', 'Used up']

export function CouponsPage() {
  const [coupons, setCoupons] = useState<Coupon[] | null>(null)
  const [search, setSearch] = useState('')
  const [filter, setFilter] = useState<StatusFilter>('All')
  const [creating, setCreating] = useState(false)
  const [editing, setEditing] = useState<Coupon | undefined>()
  const [deleting, setDeleting] = useState<Coupon | null>(null)
  const [copied, setCopied] = useState<string | null>(null)
  const [error, setError] = useState('')

  const load = () =>
    listCoupons()
      .then((list) => {
        setCoupons(list)
        setError('')
      })
      .catch((failure: Error) => setError(failure.message))

  useEffect(() => {
    load()
  }, [])

  const counts = useMemo(() => {
    const result: Record<StatusFilter, number> = { All: 0, Active: 0, Paused: 0, Expired: 0, 'Used up': 0 }
    for (const coupon of coupons ?? []) {
      result.All += 1
      result[couponStatus(coupon)] += 1
    }
    return result
  }, [coupons])

  const rows = useMemo(() => {
    const query = search.trim().toLowerCase()
    return (coupons ?? []).filter(
      (coupon) =>
        (filter === 'All' || couponStatus(coupon) === filter) &&
        (!query || [coupon.code, coupon.description].some((value) => value.toLowerCase().includes(query))),
    )
  }, [coupons, search, filter])

  const totals = useMemo(() => {
    const redemptions = (coupons ?? []).flatMap((coupon) => coupon.redemptions)
    return {
      count: redemptions.length,
      given: redemptions.reduce((sum, item) => sum + item.discountAmount, 0),
    }
  }, [coupons])

  const copyCode = async (code: string) => {
    await navigator.clipboard?.writeText(code)
    setCopied(code)
    setTimeout(() => setCopied((current) => (current === code ? null : current)), 1500)
  }

  const togglePaused = async (coupon: Coupon) => {
    try {
      await setCouponPaused(coupon.id, !coupon.paused)
      await load()
    } catch (failure) {
      setError((failure as Error).message)
    }
  }

  const confirmDelete = async (coupon: Coupon) => {
    await deleteCoupon(coupon.id)
    setDeleting(null)
    await load()
  }

  const columns: Column<Coupon>[] = [
    {
      key: 'code',
      header: 'Code',
      width: 250,
      render: (coupon) => (
        <span className="flex min-w-0 items-center gap-1">
          <Link
            to={`/super-admin/coupons/${coupon.id}`}
            className="truncate font-mono text-[13px] leading-4.5 font-semibold text-content-link hover:underline"
          >
            {coupon.code}
          </Link>
          <IconButton
            icon={Copy}
            size="sm"
            label={copied === coupon.code ? 'Copied' : `Copy ${coupon.code}`}
            className={copied === coupon.code ? 'text-success-fg' : undefined}
            onClick={() => copyCode(coupon.code)}
          />
        </span>
      ),
    },
    {
      key: 'discount',
      header: 'Discount',
      width: 160,
      render: (coupon) => <span className="truncate text-sm leading-5 font-medium">{discountLabel(coupon)}</span>,
    },
    {
      key: 'audience',
      header: 'For',
      width: 150,
      render: (coupon) => (
        <Tag tone={coupon.audience === 'New tenants' ? 'brand' : coupon.audience === 'Existing tenants' ? 'info' : 'neutral'}>
          {coupon.audience}
        </Tag>
      ),
    },
    {
      key: 'used',
      header: 'Used by tenants',
      width: 170,
      render: (coupon) => (
        <span className="flex w-full flex-col gap-1">
          <span className="text-[13px] leading-4.5">
            {coupon.redemptions.length}
            <span className="text-content-tertiary">
              {coupon.maxTenants === null ? ' · no limit' : ` of ${coupon.maxTenants}`}
            </span>
          </span>
          {coupon.maxTenants !== null && (
            <ProgressBar
              percent={(coupon.redemptions.length / coupon.maxTenants) * 100}
              label={`${coupon.code} usage`}
            />
          )}
        </span>
      ),
    },
    {
      key: 'expires',
      header: 'Expires',
      width: 130,
      render: (coupon) => (
        <span className="truncate text-[13px] leading-4.5 text-content-secondary">
          {coupon.expiresAt ? formatDate(coupon.expiresAt) : 'Never'}
        </span>
      ),
    },
    {
      key: 'status',
      header: 'Status',
      width: 120,
      render: (coupon) => <CouponStatusPill status={couponStatus(coupon)} />,
    },
    {
      key: 'actions',
      header: 'Actions',
      render: (coupon) => (
        <span className="flex items-center justify-end gap-1">
          <IconButton icon={Pencil} size="sm" label={`Edit ${coupon.code}`} onClick={() => setEditing(coupon)} />
          <IconButton
            icon={coupon.paused ? Play : Pause}
            size="sm"
            label={coupon.paused ? `Resume ${coupon.code}` : `Pause ${coupon.code}`}
            onClick={() => togglePaused(coupon)}
          />
          <IconButton
            icon={Trash2}
            size="sm"
            label={`Delete ${coupon.code}`}
            className="hover:text-danger-fg"
            onClick={() => setDeleting(coupon)}
          />
        </span>
      ),
    },
  ]

  return (
    <div className="flex flex-col gap-6">
      <PageHeader
        title="Coupons"
        description="Discount codes that companies enter when they choose or change their plan."
        actions={
          <Button className="font-semibold!" onClick={() => setCreating(true)}>
            <Plus size={18} />
            Create coupon
          </Button>
        }
      />

      {error && (
        <p role="alert" className="text-sm leading-5 text-danger-fg">
          {error}
        </p>
      )}

      <div className="grid grid-cols-3 items-start gap-4">
        <KpiCard label="Active coupons" value={String(counts.Active)} icon={TagIcon} />
        <KpiCard label="Times used" value={String(totals.count)} icon={UsersRound} />
        <KpiCard label="Discount given" value={formatLkr(totals.given)} icon={Wallet} />
      </div>

      <div className="flex flex-wrap items-center gap-3">
        <SearchField
          className="w-65"
          placeholder="Search code or description…"
          value={search}
          onChange={(event) => setSearch(event.target.value)}
        />
        {FILTERS.map((name) => (
          <FilterChip
            key={name}
            label={name}
            count={coupons ? counts[name] : undefined}
            selected={filter === name}
            onClick={() => setFilter(name)}
          />
        ))}
      </div>

      <div className="overflow-hidden rounded-xl border border-line bg-surface">
        <Table
          columns={columns}
          rows={rows}
          rowKey={(coupon) => coupon.id}
          empty={
            <p className="px-4 py-10 text-center text-sm leading-5 text-content-secondary">
              {coupons === null
                ? error
                  ? 'Coupons could not be loaded.'
                  : 'Loading coupons…'
                : coupons.length === 0
                  ? 'No coupons yet. Create the first one.'
                  : 'No coupons match this search.'}
            </p>
          }
        />
      </div>

      <CouponFormDrawer
        open={creating || Boolean(editing)}
        coupon={editing}
        onClose={() => {
          setCreating(false)
          setEditing(undefined)
        }}
        onSaved={async () => {
          setCreating(false)
          setEditing(undefined)
          await load()
        }}
      />
      <DeleteCouponModal coupon={deleting} onClose={() => setDeleting(null)} onConfirm={confirmDelete} />
    </div>
  )
}
