import type { TagTone } from '../../components/ui'
import type {
  Announcement,
  AnnouncementAudience,
  AnnouncementKind,
  AnnouncementStatus,
  DeliveryStatus,
} from '../../types/announcement'

export const KINDS: AnnouncementKind[] = ['Promotion', 'Maintenance', 'Product update', 'Billing notice', 'General']

export const kindTone: Record<AnnouncementKind, TagTone> = {
  Promotion: 'brand',
  Maintenance: 'info',
  'Product update': 'neutral',
  'Billing notice': 'neutral',
  General: 'neutral',
}

export const STATUSES: AnnouncementStatus[] = ['Sent', 'Scheduled', 'Draft']

export const DELIVERY_STATUSES: DeliveryStatus[] = ['Delivered', 'Opened', 'Failed', 'Pending']

export function audienceLabel(audience: AnnouncementAudience): string {
  if (audience.kind === 'All tenants') return 'All tenants'
  if (audience.kind === 'By plan') return audience.plans.length ? `${audience.plans.join(', ')} plans` : 'No plan chosen'
  const count = audience.companyIds.length
  return count === 1 ? '1 chosen tenant' : `${count} chosen tenants`
}

export function channelLabel(announcement: Pick<Announcement, 'sendInApp' | 'sendEmail'>): string {
  if (announcement.sendInApp && announcement.sendEmail) return 'In-app and email'
  return announcement.sendEmail ? 'Email' : 'In-app'
}

// Delivery numbers for the report. Opened counts as delivered too.
export function deliveryStats(announcement: Announcement) {
  const rows = announcement.deliveries
  const failed = rows.filter((row) => row.status === 'Failed').length
  const opened = rows.filter((row) => row.status === 'Opened').length
  const pending = rows.filter((row) => row.status === 'Pending').length
  const delivered = rows.length - failed - pending
  const companies = new Set(rows.map((row) => row.companyId)).size
  return { total: rows.length, companies, delivered, opened, failed, pending }
}
