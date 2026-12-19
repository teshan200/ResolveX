import type {
  RegisterTenantRequest,
  RegisterTenantResponse,
  VerifyEmailResponse,
} from '../types/tenant'
import { postJson } from './api'

// POST /api/v1/tenants/register
export function registerTenant(request: RegisterTenantRequest): Promise<RegisterTenantResponse> {
  return postJson('/api/v1/tenants/register', request)
}

// POST /api/v1/tenants/resend-verification (always answers 202)
export async function resendVerificationEmail(email: string): Promise<void> {
  await postJson('/api/v1/tenants/resend-verification', { email })
}

// POST /api/v1/tenants/verify-email (the token comes from the link in the email)
export function verifyEmail(token: string): Promise<VerifyEmailResponse> {
  return postJson('/api/v1/tenants/verify-email', { token })
}
