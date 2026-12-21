import { CalendarClock, CircleAlert, CircleCheck, Clock, Eye, FilePen, Send } from 'lucide-react'
import type { LucideIcon } from 'lucide-react'
import { StatusPill } from '../../components/ui'
import type { PillTone } from '../../components/ui'
import type { AnnouncementStatus, DeliveryStatus } from '../../types/announcement'

const announcementStyles: Record<AnnouncementStatus, { tone: PillTone; icon: LucideIcon }> = {
  Sent: { tone: 'resolved', icon: Send },
  Scheduled: { tone: 'new', icon: CalendarClock },
  Draft: { tone: 'neutral', icon: FilePen },
}

export function AnnouncementStatusPill({ status }: { status: AnnouncementStatus }) {
  const { tone, icon } = announcementStyles[status]
  return (
    <StatusPill tone={tone} icon={icon}>
      {status}
    </StatusPill>
  )
}

const deliveryStyles: Record<DeliveryStatus, { tone: PillTone; icon: LucideIcon }> = {
  Delivered: { tone: 'resolved', icon: CircleCheck },
  Opened: { tone: 'assigned', icon: Eye },
  Failed: { tone: 'escalated', icon: CircleAlert },
  Pending: { tone: 'neutral', icon: Clock },
}

export function DeliveryStatusPill({ status }: { status: DeliveryStatus }) {
  const { tone, icon } = deliveryStyles[status]
  return (
    <StatusPill tone={tone} icon={icon}>
      {status}
    </StatusPill>
  )
}
