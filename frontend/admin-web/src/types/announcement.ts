export type AnnouncementKind = 'Promotion' | 'Maintenance' | 'Product update' | 'Billing notice' | 'General'

export type AnnouncementStatus = 'Draft' | 'Scheduled' | 'Sent'

// Everyone, every company on some plans, or companies picked by hand.
export type AudienceKind = 'All tenants' | 'By plan' | 'Specific tenants'

export type DeliveryStatus = 'Delivered' | 'Opened' | 'Failed' | 'Pending'

export interface AnnouncementAudience {
  kind: AudienceKind
  // Plan names, when kind is 'By plan'.
  plans: string[]
  // Company ids, when kind is 'Specific tenants'.
  companyIds: string[]
}

export interface AnnouncementDelivery {
  companyId: string
  companyName: string
  adminEmail: string
  // The in-app banner and the email are tracked separately.
  channel: 'In-app' | 'Email'
  status: DeliveryStatus
  // ISO date and time, or null while pending.
  at: string | null
  // Why it failed, e.g. a bounced address.
  reason?: string
}

export interface Announcement {
  id: string
  kind: AnnouncementKind
  title: string
  message: string
  linkLabel: string
  linkUrl: string
  // A local preview address of the chosen picture, until the backend stores it.
  imageUrl: string | null
  imageName: string | null
  audience: AnnouncementAudience
  sendInApp: boolean
  sendEmail: boolean
  status: AnnouncementStatus
  // ISO date and time. For a draft this is when it was last saved.
  createdAt: string
  // When it goes out (Scheduled) or went out (Sent).
  sendAt: string | null
  deliveries: AnnouncementDelivery[]
}

export interface AnnouncementInput {
  kind: AnnouncementKind
  title: string
  message: string
  linkLabel: string
  linkUrl: string
  imageUrl: string | null
  imageName: string | null
  audience: AnnouncementAudience
  sendInApp: boolean
  sendEmail: boolean
  // Null means send now.
  scheduleAt: string | null
  asDraft: boolean
}

export interface AudienceCompany {
  id: string
  name: string
  adminEmail: string
  plan: string | null
}
