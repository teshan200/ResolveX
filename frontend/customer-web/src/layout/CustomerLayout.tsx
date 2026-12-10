import { useMemo, useState } from 'react'
import { Outlet } from 'react-router-dom'
import { mockBranding } from '../mocks/branding'
import { BrandHeader } from './BrandHeader'
import { CustomerHeader } from './CustomerHeader'
import { HeaderBrandingContext } from './headerBranding'
import type { HeaderBranding } from './headerBranding'

// Phones (the main case, Figma frames are 390px) fill the screen. From tablet width the app becomes a
// centred card that grows a little with the screen, so lines stay short and easy to read.
// `branded` shows the restaurant header; screens without a known restaurant use the ResolveX one.
export function CustomerLayout({ branded = true }: { branded?: boolean }) {
  // Set by the QR form from the branch the API returns. Case screens use the default until
  // ticket-service can tell us the branch of a case.
  const [branding, setBranding] = useState<HeaderBranding | null>(null)
  const context = useMemo(() => ({ setBranding }), [])
  const shown: HeaderBranding = branding ?? {
    title: mockBranding.restaurant,
    subtitle: mockBranding.location,
  }

  return (
    <HeaderBrandingContext.Provider value={context}>
      {/* dvh follows the visible area on phones, where the browser bars slide in and out. */}
      <div className="min-h-dvh bg-muted sm:px-6 sm:py-8">
        {/* overflow-clip (not hidden) keeps the sticky submit bar working inside the rounded card. */}
        <div className="mx-auto flex min-h-dvh w-full max-w-[430px] flex-col overflow-clip bg-canvas sm:min-h-[calc(100dvh-4rem)] sm:max-w-[560px] sm:rounded-2xl sm:border sm:border-line sm:shadow-sm lg:max-w-[640px]">
          {branded ? <CustomerHeader title={shown.title} subtitle={shown.subtitle} loading={shown.loading} /> : <BrandHeader />}
          <main className="flex flex-1 flex-col sm:px-2 lg:px-4">
            <Outlet />
          </main>
        </div>
      </div>
    </HeaderBrandingContext.Provider>
  )
}
