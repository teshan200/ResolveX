// The company's plan, kept by tenant-service. Card details are never typed here: paying happens on PayHere's page.

import type { PlanId } from '../types/plan'
import { API_BASE_URL, authedJson } from './api'

export interface Subscription {
  status: 'NONE' | 'TRIALING' | 'TRIAL_EXPIRED' | 'ACTIVE' | 'PAST_DUE' | 'CANCELLED'
  planId: PlanId | null
  outlets: number | null
  amount: number | null
  trialEndsAt: string | null
  nextPaymentOn: string | null
  paidUntil: string | null
  cancellable: boolean
  companyName: string
  email: string
  organizationId: string
}

export function fetchSubscription(): Promise<Subscription> {
  return authedJson(API_BASE_URL, 'GET', '/api/v1/subscription')
}

export function startTrial(planId: PlanId, outlets: number): Promise<Subscription> {
  return authedJson(API_BASE_URL, 'POST', '/api/v1/subscription/trial', { planId, outlets })
}

export interface CouponQuote {
  code: string
  monthlyPrice: number
  discount: number
  firstPayment: number
}

/** What a coupon takes off the first payment. Nothing is charged or reserved. */
export function checkCoupon(planId: PlanId, outlets: number, code: string): Promise<CouponQuote> {
  return authedJson(API_BASE_URL, 'POST', '/api/v1/subscription/coupon', { planId, outlets, code })
}

/** Asks the server for a signed checkout, then sends the browser to PayHere with it. */
export async function payWithPayHere(request: {
  planId: PlanId
  outlets: number
  address: string
  city: string
  couponCode?: string
}): Promise<void> {
  const checkout = await authedJson<{ action: string; fields: Record<string, string> }>(
    API_BASE_URL,
    'POST',
    '/api/v1/subscription/checkout',
    request,
  )
  const form = document.createElement('form')
  form.method = 'post'
  form.action = checkout.action
  for (const [name, value] of Object.entries(checkout.fields)) {
    const input = document.createElement('input')
    input.type = 'hidden'
    input.name = name
    input.value = value
    form.appendChild(input)
  }
  document.body.appendChild(form)
  form.submit()
}

/** What the company may use right now. The server enforces this; the web app only explains it. */
export interface Access {
  level: 'FULL' | 'GRACE' | 'BLOCKED' | 'NO_PLAN'
  reason: 'ACTIVE' | 'TRIALING' | 'TRIAL_EXPIRED' | 'PAST_DUE' | 'CANCELLED' | 'NONE'
  endsAt: string | null
}

export function fetchAccess(): Promise<Access> {
  return authedJson(API_BASE_URL, 'GET', '/api/v1/subscription/access')
}

export interface Payment {
  id: string
  date: string
  amount: number
  status: 'PAID' | 'FAILED'
  cardMethod: string | null
  cardLast4: string | null
  cardExpiry: string | null
}

export function fetchPayments(): Promise<Payment[]> {
  return authedJson(API_BASE_URL, 'GET', '/api/v1/subscription/payments')
}

export function cancelSubscription(): Promise<Subscription> {
  return authedJson(API_BASE_URL, 'POST', '/api/v1/subscription/cancel')
}
