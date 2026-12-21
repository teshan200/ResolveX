import { Sparkles } from 'lucide-react'
import { useState } from 'react'
import { Button, Drawer, FilterChip, Input, Select, Toggle } from '../../components/ui'
import { createCoupon, generateCouponCode, isCodeTaken, updateCoupon } from '../../services/couponService'
import type { Coupon, CouponAudience, CouponInput, DiscountType } from '../../types/coupon'

const AUDIENCES: CouponAudience[] = ['New tenants', 'Existing tenants', 'All tenants']

const AUDIENCE_HELP: Record<CouponAudience, string> = {
  'New tenants': 'Only companies that have never paid or used a trial can use it.',
  'Existing tenants': 'Only companies that already have a paid plan can use it.',
  'All tenants': 'Any company can use it.',
}

const CODE_PATTERN = /^[A-Z0-9][A-Z0-9-]{2,18}[A-Z0-9]$/

interface CouponFormDrawerProps {
  open: boolean
  // Present when editing.
  coupon?: Coupon
  onClose: () => void
  onSaved: (coupon: Coupon) => void
}

const today = () => new Date().toISOString().slice(0, 10)

export function CouponFormDrawer(props: CouponFormDrawerProps) {
  // Remount on every open so the form always starts from the coupon (or empty).
  return props.open ? <CouponForm key={props.coupon?.id ?? 'new'} {...props} /> : null
}

function CouponForm({ coupon, onClose, onSaved }: CouponFormDrawerProps) {
  const editing = Boolean(coupon)
  // A code that customers already used must not change, or the history would no longer match.
  const codeLocked = Boolean(coupon && coupon.redemptions.length > 0)
  const used = coupon?.redemptions.length ?? 0

  const [code, setCode] = useState(coupon?.code ?? '')
  const [description, setDescription] = useState(coupon?.description ?? '')
  const [discountType, setDiscountType] = useState<DiscountType>(coupon?.discountType ?? 'Percent')
  const [value, setValue] = useState(coupon ? String(coupon.value) : '')
  const [audience, setAudience] = useState<CouponAudience>(coupon?.audience ?? 'New tenants')
  const [hasExpiry, setHasExpiry] = useState(Boolean(coupon?.expiresAt))
  const [expiresAt, setExpiresAt] = useState(coupon?.expiresAt ?? '')
  const [hasLimit, setHasLimit] = useState(coupon?.maxTenants != null)
  const [maxTenants, setMaxTenants] = useState(coupon?.maxTenants != null ? String(coupon.maxTenants) : '')
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [saving, setSaving] = useState(false)

  const validate = async () => {
    const found: Record<string, string> = {}
    const cleanCode = code.trim().toUpperCase()
    if (!CODE_PATTERN.test(cleanCode)) {
      found.code = 'Use 4 to 20 letters, numbers or dashes, and start and end with a letter or number.'
    } else if (await isCodeTaken(cleanCode, coupon?.id)) {
      found.code = 'This code is already used by another coupon.'
    }
    if (!description.trim()) found.description = 'Add a short description so you remember what it is for.'

    const amount = Number(value)
    if (!value || !Number.isFinite(amount) || amount <= 0) {
      found.value = 'Enter a number greater than 0.'
    } else if (discountType === 'Percent' && (amount > 100 || !Number.isInteger(amount))) {
      found.value = 'Enter a whole percentage from 1 to 100.'
    }
    if (hasExpiry) {
      if (!expiresAt) found.expiresAt = 'Pick the last day the coupon can be used.'
      else if (!editing && expiresAt < today()) found.expiresAt = 'The date cannot be in the past.'
    }
    if (hasLimit) {
      const limit = Number(maxTenants)
      if (!Number.isInteger(limit) || limit < 1) found.maxTenants = 'Enter a whole number of 1 or more.'
      else if (limit < used) found.maxTenants = `${used} tenants have already used it, so the limit cannot be lower.`
    }
    return found
  }

  const handleSave = async () => {
    setSaving(true)
    const found = await validate()
    setErrors(found)
    if (Object.keys(found).length > 0) {
      setSaving(false)
      return
    }
    const input: CouponInput = {
      code,
      description: description.trim(),
      discountType,
      value: Number(value),
      audience,
      expiresAt: hasExpiry ? expiresAt : null,
      maxTenants: hasLimit ? Number(maxTenants) : null,
    }
    const saved = coupon ? await updateCoupon(coupon.id, input) : await createCoupon(input)
    setSaving(false)
    if (saved) onSaved(saved)
  }

  return (
    <Drawer
      open
      title={editing ? 'Edit coupon' : 'Create coupon'}
      description={
        editing
          ? 'Changes apply to future uses. Companies that already used it keep their discount.'
          : 'Companies enter this code when they choose or change their plan.'
      }
      onClose={onClose}
      footer={
        <>
          <Button variant="outline" className="font-semibold!" onClick={onClose}>
            Cancel
          </Button>
          <Button className="font-semibold!" loading={saving} onClick={handleSave}>
            {editing ? 'Save changes' : 'Create coupon'}
          </Button>
        </>
      }
    >
      <div className="flex flex-col gap-5">
        <Input
          label="Coupon code"
          placeholder="e.g. WELCOME20"
          value={code}
          disabled={codeLocked}
          onChange={(event) => setCode(event.target.value.toUpperCase())}
          error={errors.code}
          helper={
            codeLocked
              ? 'The code cannot change because companies have already used it.'
              : 'Type your own code, or let ResolveX generate one.'
          }
          trailing={
            codeLocked ? undefined : (
              <button
                type="button"
                onClick={() => setCode(generateCouponCode())}
                className="flex shrink-0 cursor-pointer items-center gap-1 rounded-md bg-brand-subtle px-2 py-1 text-xs leading-4 font-semibold text-content-brand hover:bg-brand-muted"
              >
                <Sparkles size={12} />
                Generate
              </button>
            )
          }
        />

        <Input
          label="Description"
          placeholder="e.g. 20% off the first invoice"
          value={description}
          onChange={(event) => setDescription(event.target.value)}
          error={errors.description}
          helper="Only you see this. It helps you tell coupons apart."
        />

        <div className="flex flex-col gap-1.5">
          <span className="text-[13px] leading-4.5 font-medium">Discount</span>
          <div className="flex gap-2">
            <FilterChip
              label="Percentage (%)"
              selected={discountType === 'Percent'}
              onClick={() => setDiscountType('Percent')}
            />
            <FilterChip
              label="Fixed amount (LKR)"
              selected={discountType === 'Fixed'}
              onClick={() => setDiscountType('Fixed')}
            />
          </div>
        </div>
        <Input
          label={discountType === 'Percent' ? 'Percentage off' : 'Amount off (LKR)'}
          type="number"
          min={1}
          inputMode="numeric"
          placeholder={discountType === 'Percent' ? '20' : '5000'}
          value={value}
          onChange={(event) => setValue(event.target.value)}
          error={errors.value}
          trailing={
            <span className="text-sm leading-5 text-content-secondary">
              {discountType === 'Percent' ? '%' : 'LKR'}
            </span>
          }
        />

        <div className="flex flex-col gap-1.5">
          <Select
            label="Who can use it"
            options={AUDIENCES}
            value={audience}
            onChange={(event) => setAudience(event.target.value as CouponAudience)}
          />
          <p className="text-xs leading-4 text-content-tertiary">{AUDIENCE_HELP[audience]}</p>
        </div>

        <div className="flex flex-col gap-3 rounded-lg border border-line-subtle p-4">
          <Toggle checked={hasExpiry} onChange={setHasExpiry} label="Expires on a date" />
          {hasExpiry ? (
            <Input
              label="Last day it can be used"
              type="date"
              min={editing ? undefined : today()}
              value={expiresAt}
              onChange={(event) => setExpiresAt(event.target.value)}
              error={errors.expiresAt}
            />
          ) : (
            <p className="text-xs leading-4 text-content-tertiary">It never expires.</p>
          )}
        </div>

        <div className="flex flex-col gap-3 rounded-lg border border-line-subtle p-4">
          <Toggle checked={hasLimit} onChange={setHasLimit} label="Limit how many tenants can use it" />
          {hasLimit ? (
            <Input
              label="Number of tenants"
              type="number"
              min={Math.max(1, used)}
              inputMode="numeric"
              placeholder="50"
              value={maxTenants}
              onChange={(event) => setMaxTenants(event.target.value)}
              error={errors.maxTenants}
              helper="Each company can use a coupon once."
            />
          ) : (
            <p className="text-xs leading-4 text-content-tertiary">Any number of tenants can use it.</p>
          )}
        </div>
      </div>
    </Drawer>
  )
}
