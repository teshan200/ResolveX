export interface RegisterTenantRequest {
  companyName: string
  adminName: string
  phone: string
  email: string
  password: string
  acceptTerms: boolean
}

export interface RegisterTenantResponse {
  tenantId: string
  email: string
}

export interface VerifyEmailResponse {
  tenantId: string
  email: string
  status: 'PENDING' | 'ACTIVE' | 'SUSPENDED'
}
