import { API_BASE_URL, authedJson } from './api'

// The "Exceptions" in a tenant admin's settings: dates the company is closed. They live in tenant-service.
const PATH = '/api/v1/closure-dates'

/** Times are 24-hour, for example "16:00". Dates are "2027-01-04". */
export interface ClosurePeriod {
  from: string
  to: string
}

export interface ClosureDateInput {
  date: string
  allDay: boolean
  periods: ClosurePeriod[]
  remarks: string
}

export interface ClosureDate extends ClosureDateInput {
  id: string
}

/** Nearest date first; past dates are left out by the server. */
export const listClosureDates = () => authedJson<ClosureDate[]>(API_BASE_URL, 'GET', PATH)

export const createClosureDate = (input: ClosureDateInput) =>
  authedJson<ClosureDate>(API_BASE_URL, 'POST', PATH, input)

export const updateClosureDate = (id: string, input: ClosureDateInput) =>
  authedJson<ClosureDate>(API_BASE_URL, 'PUT', `${PATH}/${id}`, input)

export const deleteClosureDate = (id: string) => authedJson<void>(API_BASE_URL, 'DELETE', `${PATH}/${id}`)
