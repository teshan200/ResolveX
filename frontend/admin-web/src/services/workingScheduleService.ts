import { pickerTime, to24Hour } from '../features/tenant-admin/times'
import { API_BASE_URL, authedJson } from './api'

// The weekly opening hours in a tenant admin's settings. They live in tenant-service.
const PATH = '/api/v1/working-schedule'

interface ApiDay {
  /** "MONDAY" to "SUNDAY". */
  day: string
  holiday: boolean
  /** 24-hour, for example "09:00". */
  open: string
  close: string
}

export interface ScheduleDay {
  /** "Monday". */
  day: string
  /** True when the branches are closed on this day. */
  holiday: boolean
  /** As the time picker shows it, for example "09:00 AM". */
  open: string
  close: string
}

const fromApi = (d: ApiDay): ScheduleDay => ({
  day: d.day[0] + d.day.slice(1).toLowerCase(),
  holiday: d.holiday,
  open: pickerTime(d.open),
  close: pickerTime(d.close),
})

export async function getWorkingSchedule(): Promise<ScheduleDay[]> {
  return (await authedJson<ApiDay[]>(API_BASE_URL, 'GET', PATH)).map(fromApi)
}

export async function saveWorkingSchedule(schedule: ScheduleDay[]): Promise<ScheduleDay[]> {
  const days = schedule.map((d) => ({
    day: d.day.toUpperCase(),
    holiday: d.holiday,
    open: to24Hour(d.open),
    close: to24Hour(d.close),
  }))
  return (await authedJson<ApiDay[]>(API_BASE_URL, 'PUT', PATH, { days })).map(fromApi)
}
