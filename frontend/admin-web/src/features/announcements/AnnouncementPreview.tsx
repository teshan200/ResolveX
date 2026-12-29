import { Bell, ExternalLink, Megaphone } from 'lucide-react'
import { useState } from 'react'
import { FilterChip, Tag } from '../../components/ui'
import type { Announcement } from '../../types/announcement'
import { kindTone } from './announcementMeta'

type PreviewData = Pick<Announcement, 'kind' | 'title' | 'message' | 'linkLabel' | 'linkUrl' | 'imageUrl'>

// How the announcement looks to a company: as a banner inside the app, and as an email.
export function AnnouncementPreview({ data }: { data: PreviewData }) {
  const [view, setView] = useState<'In-app' | 'Email'>('In-app')
  const title = data.title.trim() || 'Your title appears here'
  const message = data.message.trim() || 'Your message appears here.'
  const link = data.linkLabel.trim() && data.linkUrl.trim()

  return (
    <div className="flex flex-col gap-3">
      <div className="flex gap-2">
        <FilterChip label="In-app banner" selected={view === 'In-app'} onClick={() => setView('In-app')} />
        <FilterChip label="Email" selected={view === 'Email'} onClick={() => setView('Email')} />
      </div>

      {view === 'In-app' ? (
        <div className="rounded-lg border border-info-border bg-info-bg p-4">
          <div className="flex items-start gap-3">
            <Bell size={18} className="mt-0.5 shrink-0 text-info-fg" />
            <div className="flex min-w-0 flex-1 flex-col gap-1">
              <div className="flex items-center gap-2">
                <Tag tone={kindTone[data.kind]}>{data.kind}</Tag>
              </div>
              <p className="text-sm leading-5 font-semibold wrap-break-word">{title}</p>
              <p className="text-[13px] leading-4.5 whitespace-pre-line text-content-secondary wrap-break-word">
                {message}
              </p>
              {data.imageUrl && (
                <img src={data.imageUrl} alt="" className="mt-1 max-h-40 w-full rounded-md object-cover" />
              )}
              {link && (
                <span className="mt-1 flex w-fit items-center gap-1 text-[13px] leading-4.5 font-semibold text-content-link">
                  {data.linkLabel}
                  <ExternalLink size={13} />
                </span>
              )}
            </div>
          </div>
        </div>
      ) : (
        <div className="overflow-hidden rounded-lg border border-line bg-surface">
          <div className="flex flex-col gap-0.5 border-b border-line-subtle bg-canvas px-4 py-3">
            <p className="text-xs leading-4 text-content-tertiary">From: ResolveX &lt;no-reply@resolvex.lk&gt;</p>
            <p className="text-[13px] leading-4.5 font-semibold wrap-break-word">{title}</p>
          </div>
          <div className="flex flex-col gap-3 px-4 py-4">
            <span className="flex items-center gap-2 text-sm leading-5 font-semibold text-content-brand">
              <Megaphone size={16} />
              ResolveX
            </span>
            {data.imageUrl && <img src={data.imageUrl} alt="" className="max-h-44 w-full rounded-md object-cover" />}
            <p className="text-sm leading-5 whitespace-pre-line wrap-break-word">{message}</p>
            {link && (
              <span className="flex h-9 w-fit items-center rounded-md bg-brand px-4 text-[13px] leading-4.5 font-semibold text-on-brand">
                {data.linkLabel}
              </span>
            )}
            <p className="border-t border-line-subtle pt-3 text-xs leading-4 text-content-tertiary">
              You receive this because you are an administrator of a ResolveX company.
            </p>
          </div>
        </div>
      )}
    </div>
  )
}
