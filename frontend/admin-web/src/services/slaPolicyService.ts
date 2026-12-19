import { authedJson } from './api'

// SLA policies (sla-service). No gateway exists yet, so the web app calls the service directly.
export const SLA_API_URL = import.meta.env.VITE_SLA_API_URL ?? 'http://localhost:8085'

// Set VITE_SLA_MOCK=true in .env to try the screen with sample data instead of calling sla-service.
const useMock = import.meta.env.VITE_SLA_MOCK === 'true'

export type SlaPriority = 'Critical' | 'High' | 'Medium' | 'Normal'

/** The targets for one priority. Times are whole minutes. */
export interface SlaPolicy {
  priority: SlaPriority
  acknowledgeMinutes: number
  resolveMinutes: number
  warnAtPercent: number
}

interface PolicySet {
  policies: SlaPolicy[]
}

const path = '/api/v1/sla-policies'

/** The company's targets, most urgent first. A new company gets the default targets from the service. */
export async function getSlaPolicies(): Promise<SlaPolicy[]> {
  if (useMock) return mockGet()
  return (await authedJson<PolicySet>(SLA_API_URL, 'GET', path)).policies
}

/** Saves all four priorities. A 400 carries errors keyed like "High.resolveMinutes". */
export async function saveSlaPolicies(policies: SlaPolicy[]): Promise<SlaPolicy[]> {
  if (useMock) return mockSave(policies)
  return (await authedJson<PolicySet>(SLA_API_URL, 'PUT', path, { policies })).policies
}

// ---- Sample data (VITE_SLA_MOCK=true): the service's default targets, kept until the page is reloaded ----

let mockPolicies: SlaPolicy[] = [
  { priority: 'Critical', acknowledgeMinutes: 5, resolveMinutes: 30, warnAtPercent: 60 },
  { priority: 'High', acknowledgeMinutes: 15, resolveMinutes: 45, warnAtPercent: 80 },
  { priority: 'Medium', acknowledgeMinutes: 30, resolveMinutes: 120, warnAtPercent: 80 },
  { priority: 'Normal', acknowledgeMinutes: 60, resolveMinutes: 480, warnAtPercent: 90 },
]

async function mockGet(): Promise<SlaPolicy[]> {
  await new Promise((resolve) => setTimeout(resolve, 200))
  return structuredClone(mockPolicies)
}

async function mockSave(policies: SlaPolicy[]): Promise<SlaPolicy[]> {
  await new Promise((resolve) => setTimeout(resolve, 200))
  mockPolicies = structuredClone(policies)
  return structuredClone(mockPolicies)
}
