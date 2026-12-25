import type { Coupon, CouponAudience, CouponInput, DiscountType } from '../types/coupon'
import { API_BASE_URL, ApiError, authedJson } from './api'

// Coupons live in tenant-service; only super admins may call these.
const PATH = '/api/v1/platform/coupons'

const DISCOUNTS = { PERCENT: 'Percent', FIXED: 'Fixed' } as const
const AUDIENCES = { NEW: 'New tenants', EXISTING: 'Existing tenants', ALL: 'All tenants' } as const
const PLANS: Record<string, string> = { basic: 'Basic', pro: 'Pro', enterprise: 'Enterprise' }

interface ApiCoupon {
  id: string
  code: string
  description: string
  discountType: keyof typeof DISCOUNTS
  value: number
  audience: keyof typeof AUDIENCES
  expiresOn: string | null
  maxTenants: number | null
  paused: boolean
  createdAt: string
  redemptions: {
    id: string
    companyId: string
    companyName: string
    adminEmail: string
    planId: string
    tenantKind: 'NEW' | 'EXISTING'
    discountAmount: number
    invoiceRef: string
    usedAt: string
  }[]
}

function toCoupon({ expiresOn, discountType, audience, redemptions, ...rest }: ApiCoupon): Coupon {
  return {
    ...rest,
    discountType: DISCOUNTS[discountType],
    audience: AUDIENCES[audience],
    expiresAt: expiresOn,
    redemptions: redemptions.map(({ planId, tenantKind, ...use }) => ({
      ...use,
      plan: PLANS[planId.toLowerCase()] ?? planId,
      tenantKind: tenantKind === 'NEW' ? 'New' : 'Existing',
    })),
  }
}

const keyOf = <K extends string, V>(map: Record<K, V>, value: V) =>
  (Object.keys(map) as K[]).find((key) => map[key] === value) as K

const toRequest = (input: CouponInput) => ({
  code: input.code.trim().toUpperCase(),
  description: input.description,
  discountType: keyOf<keyof typeof DISCOUNTS, DiscountType>(DISCOUNTS, input.discountType),
  value: input.value,
  audience: keyOf<keyof typeof AUDIENCES, CouponAudience>(AUDIENCES, input.audience),
  expiresOn: input.expiresAt,
  maxTenants: input.maxTenants,
})

const call = <T>(method: 'GET' | 'POST' | 'PUT' | 'DELETE', path: string, body?: unknown) =>
  authedJson<T>(API_BASE_URL, method, path, body)

export async function listCoupons(): Promise<Coupon[]> {
  return (await call<ApiCoupon[]>('GET', PATH)).map(toCoupon)
}

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i

export async function getCoupon(id: string): Promise<Coupon | undefined> {
  if (!UUID.test(id)) return undefined
  try {
    return toCoupon(await call<ApiCoupon>('GET', `${PATH}/${id}`))
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) return undefined
    throw error
  }
}

const ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789'

// A readable random code, e.g. "RX-7K9Q2M". The server refuses it if it is already taken.
export function generateCouponCode(): string {
  const values = crypto.getRandomValues(new Uint8Array(6))
  return `RX-${Array.from(values, (value) => ALPHABET[value % ALPHABET.length]).join('')}`
}

export async function createCoupon(input: CouponInput): Promise<Coupon> {
  return toCoupon(await call<ApiCoupon>('POST', PATH, toRequest(input)))
}

export async function updateCoupon(id: string, input: CouponInput): Promise<Coupon> {
  return toCoupon(await call<ApiCoupon>('PUT', `${PATH}/${id}`, toRequest(input)))
}

export async function setCouponPaused(id: string, paused: boolean): Promise<Coupon> {
  return toCoupon(await call<ApiCoupon>('POST', `${PATH}/${id}/${paused ? 'pause' : 'resume'}`))
}

export async function deleteCoupon(id: string): Promise<void> {
  await call<void>('DELETE', `${PATH}/${id}`)
}
