import type { Coupon, CouponStatus } from '../../types/coupon'
import { formatLkr } from '../platform/format'

// A paused coupon stays paused even when it would otherwise be expired or used up.
export function couponStatus(coupon: Coupon, now = new Date()): CouponStatus {
  if (coupon.paused) return 'Paused'
  if (coupon.expiresAt && new Date(`${coupon.expiresAt}T23:59:59`) < now) return 'Expired'
  if (coupon.maxTenants !== null && coupon.redemptions.length >= coupon.maxTenants) return 'Used up'
  return 'Active'
}

export const discountLabel = (coupon: Pick<Coupon, 'discountType' | 'value'>) =>
  coupon.discountType === 'Percent' ? `${coupon.value}% off` : `${formatLkr(coupon.value)} off`

export const usageLabel = (coupon: Coupon) =>
  `${coupon.redemptions.length}${coupon.maxTenants === null ? '' : ` / ${coupon.maxTenants}`}`
