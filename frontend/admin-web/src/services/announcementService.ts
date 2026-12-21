import type {
  Announcement,
  AnnouncementDelivery,
  AnnouncementInput,
  AudienceCompany,
} from '../types/announcement'

// Mock implementation. Replace the bodies with real calls when the backend is ready.
// The list lives in memory, so create, edit, send and delete work until the page is reloaded.

function delay(ms = 300) {
  return new Promise((resolve) => setTimeout(resolve, ms))
}

export const PLAN_NAMES = ['Basic', 'Pro', 'Enterprise']

const audienceCompanies: AudienceCompany[] = [
  { id: 'spice-garden', name: 'Spice Garden Holdings', adminEmail: 'marcus.vance@spicegarden.lk', plan: 'Enterprise' },
  { id: 'bistrogate', name: 'BistroGate Restaurant Group', adminEmail: 'ruwan@bistrogate.com', plan: 'Enterprise' },
  { id: 'ceylon-curry', name: 'Ceylon Curry Co.', adminEmail: 'ishara@ceyloncurry.lk', plan: 'Basic' },
  { id: 'harbour-grill', name: 'Harbour Grill', adminEmail: 'sanjeewa@harbourgrill.lk', plan: 'Pro' },
  { id: 'urban-kottu', name: 'Urban Kottu Bar', adminEmail: 'kasun@urbankottu.lk', plan: 'Basic' },
  { id: 'lotus-tea', name: 'Lotus Tea Rooms', adminEmail: 'tharushi@lotustea.lk', plan: null },
]

export async function listAudienceCompanies(): Promise<AudienceCompany[]> {
  await delay(150)
  return audienceCompanies
}

// The companies a given audience reaches.
export function resolveAudience(audience: Announcement['audience']): AudienceCompany[] {
  if (audience.kind === 'All tenants') return audienceCompanies
  if (audience.kind === 'By plan') {
    return audienceCompanies.filter((company) => company.plan && audience.plans.includes(company.plan))
  }
  return audienceCompanies.filter((company) => audience.companyIds.includes(company.id))
}

function deliveriesFor(
  recipients: AudienceCompany[],
  input: Pick<Announcement, 'sendInApp' | 'sendEmail'>,
  sentAt: string,
  failing: string[] = [],
  opened: string[] = [],
): AnnouncementDelivery[] {
  return recipients.flatMap((company) => {
    const rows: AnnouncementDelivery[] = []
    if (input.sendInApp) {
      rows.push({
        companyId: company.id,
        companyName: company.name,
        adminEmail: company.adminEmail,
        channel: 'In-app',
        status: opened.includes(company.id) ? 'Opened' : 'Delivered',
        at: sentAt,
      })
    }
    if (input.sendEmail) {
      const failed = failing.includes(company.id)
      rows.push({
        companyId: company.id,
        companyName: company.name,
        adminEmail: company.adminEmail,
        channel: 'Email',
        status: failed ? 'Failed' : opened.includes(company.id) ? 'Opened' : 'Delivered',
        at: sentAt,
        reason: failed ? 'Mailbox not found (bounced)' : undefined,
      })
    }
    return rows
  })
}

const everyone = { kind: 'All tenants' as const, plans: [], companyIds: [] }

let announcements: Announcement[] = [
  {
    id: 'an-1',
    kind: 'Maintenance',
    title: 'Planned maintenance on Sunday 28 December',
    message:
      'ResolveX will be unavailable from 01:00 to 03:00 (Sri Lanka time) while we upgrade our servers. QR feedback forms will show a short notice during this time. No data will be lost.',
    linkLabel: 'Status page',
    linkUrl: 'https://status.resolvex.lk',
    imageUrl: null,
    imageName: null,
    audience: everyone,
    sendInApp: true,
    sendEmail: true,
    status: 'Scheduled',
    createdAt: '2026-12-19T09:00:00',
    sendAt: '2026-12-26T09:00:00',
    deliveries: [],
  },
  {
    id: 'an-2',
    kind: 'Promotion',
    title: 'New year offer: 10% off with NEWYEAR2027',
    message:
      'Start 2027 with ResolveX at a lower price. Use the code NEWYEAR2027 when you choose or change your plan. The offer ends on 15 January.',
    linkLabel: 'See plans',
    linkUrl: 'https://resolvex.lk/pricing',
    imageUrl: null,
    imageName: 'newyear-banner.png',
    audience: { kind: 'By plan', plans: ['Basic', 'Pro'], companyIds: [] },
    sendInApp: true,
    sendEmail: true,
    status: 'Sent',
    createdAt: '2026-12-10T13:30:00',
    sendAt: '2026-12-10T14:00:00',
    deliveries: deliveriesFor(
      audienceCompanies.filter((company) => company.plan === 'Basic' || company.plan === 'Pro'),
      { sendInApp: true, sendEmail: true },
      '2026-12-10T14:00:00',
      ['urban-kottu'],
      ['harbour-grill', 'ceylon-curry'],
    ),
  },
  {
    id: 'an-3',
    kind: 'Product update',
    title: 'AI complaint review is now available',
    message:
      'Complaints are now classified automatically and low-confidence ones wait in the new AI review queue for a manager to confirm.',
    linkLabel: 'Read what is new',
    linkUrl: 'https://resolvex.lk/news/ai-review',
    imageUrl: null,
    imageName: null,
    audience: everyone,
    sendInApp: true,
    sendEmail: false,
    status: 'Sent',
    createdAt: '2026-11-25T10:00:00',
    sendAt: '2026-11-25T10:05:00',
    deliveries: deliveriesFor(audienceCompanies, { sendInApp: true, sendEmail: false }, '2026-11-25T10:05:00', [], [
      'spice-garden',
      'bistrogate',
      'harbour-grill',
    ]),
  },
  {
    id: 'an-4',
    kind: 'Billing notice',
    title: 'Payment reminders are changing',
    message:
      'From January, we will email a reminder three days before every renewal, and one when a payment fails.',
    linkLabel: '',
    linkUrl: '',
    imageUrl: null,
    imageName: null,
    audience: { kind: 'Specific tenants', plans: [], companyIds: ['spice-garden', 'bistrogate'] },
    sendInApp: false,
    sendEmail: true,
    status: 'Draft',
    createdAt: '2026-12-20T16:10:00',
    sendAt: null,
    deliveries: [],
  },
]

export async function listAnnouncements(): Promise<Announcement[]> {
  await delay()
  return announcements
}

export async function getAnnouncement(id: string): Promise<Announcement | undefined> {
  await delay()
  return announcements.find((announcement) => announcement.id === id)
}

function build(id: string, input: AnnouncementInput, previous?: Announcement): Announcement {
  const now = new Date().toISOString().slice(0, 19)
  const status = input.asDraft ? 'Draft' : input.scheduleAt ? 'Scheduled' : 'Sent'
  const base: Announcement = {
    id,
    kind: input.kind,
    title: input.title,
    message: input.message,
    linkLabel: input.linkLabel,
    linkUrl: input.linkUrl,
    imageUrl: input.imageUrl,
    imageName: input.imageName,
    audience: input.audience,
    sendInApp: input.sendInApp,
    sendEmail: input.sendEmail,
    status,
    createdAt: previous?.createdAt ?? now,
    sendAt: status === 'Draft' ? null : (input.scheduleAt ?? now),
    deliveries: [],
  }
  if (status === 'Sent') {
    base.deliveries = deliveriesFor(resolveAudience(input.audience), base, now)
  }
  return base
}

export async function createAnnouncement(input: AnnouncementInput): Promise<Announcement> {
  await delay(500)
  const announcement = build(`an-${Date.now()}`, input)
  announcements = [announcement, ...announcements]
  return announcement
}

// Only a draft or a scheduled announcement can be changed. One that went out cannot be recalled.
export async function updateAnnouncement(
  id: string,
  input: AnnouncementInput,
): Promise<Announcement | undefined> {
  await delay(500)
  const previous = announcements.find((announcement) => announcement.id === id)
  if (!previous || previous.status === 'Sent') return undefined
  const updated = build(id, input, previous)
  announcements = announcements.map((announcement) => (announcement.id === id ? updated : announcement))
  return updated
}

export async function deleteAnnouncement(id: string): Promise<void> {
  await delay(250)
  announcements = announcements.filter((announcement) => announcement.id !== id)
}

// Sends the email again to the companies where it failed.
export async function resendFailed(id: string): Promise<Announcement | undefined> {
  await delay(600)
  const now = new Date().toISOString().slice(0, 19)
  let updated: Announcement | undefined
  announcements = announcements.map((announcement) => {
    if (announcement.id !== id) return announcement
    updated = {
      ...announcement,
      deliveries: announcement.deliveries.map((delivery) =>
        delivery.status === 'Failed'
          ? { ...delivery, status: 'Delivered' as const, at: now, reason: undefined }
          : delivery,
      ),
    }
    return updated
  })
  return updated
}

// "Check by email": one test message to the super admin's own address, before the real send.
export async function sendTestEmail(address: string): Promise<{ ok: boolean; message: string }> {
  await delay(700)
  const valid = /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(address)
  return valid
    ? { ok: true, message: `A test email was sent to ${address}.` }
    : { ok: false, message: 'Enter a valid email address.' }
}
