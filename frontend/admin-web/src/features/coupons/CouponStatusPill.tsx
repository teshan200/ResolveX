import { CircleCheck, Clock, Pause, UsersRound } from 'lucide-react'
import type { LucideIcon } from 'lucide-react'
import { StatusPill } from '../../components/ui'
import type { PillTone } from '../../components/ui'
import type { CouponStatus } from '../../types/coupon'

const styles: Record<CouponStatus, { tone: PillTone; icon: LucideIcon }> = {
  Active: { tone: 'resolved', icon: CircleCheck },
  Paused: { tone: 'reopened', icon: Pause },
  Expired: { tone: 'neutral', icon: Clock },
  'Used up': { tone: 'assigned', icon: UsersRound },
}

export function CouponStatusPill({ status }: { status: CouponStatus }) {
  const { tone, icon } = styles[status]
  return (
    <StatusPill tone={tone} icon={icon}>
      {status}
    </StatusPill>
  )
}
