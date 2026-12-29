export type DiscountType = 'Percent' | 'Fixed'


export type CouponStatus = 'Active' | 'Paused' | 'Expired' | 'Used up'

export interface CouponRedemption {
  id: string
  companyId: string
  companyName: string
  adminEmail: string
  plan: string
  // The company was new or already a customer when it used the coupon.
  tenantKind: 'New' | 'Existing'
  // LKR taken off the first invoice.
  discountAmount: number
  invoiceRef: string
  // ISO date and time.
  usedAt: string
}

export interface Coupon {
  id: string
  code: string
  description: string
  discountType: DiscountType
  // A percentage (1 to 100) or an LKR amount.
  value: number
  // Optional: ISO date. Null means it never expires.
  expiresAt: string | null
  // Optional: how many tenants may use it. Null means no limit.
  maxTenants: number | null
  // Switched off by hand, until someone resumes it.
  paused: boolean
  createdAt: string
  redemptions: CouponRedemption[]
}

export interface CouponInput {
  code: string
  description: string
  discountType: DiscountType
  value: number
  expiresAt: string | null
  maxTenants: number | null
}
