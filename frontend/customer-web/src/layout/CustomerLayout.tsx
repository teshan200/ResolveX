import { useMemo, useState } from 'react'
import { Outlet } from 'react-router-dom'
import { mockBranding } from '../mocks/branding'
import { BrandHeader } from './BrandHeader'
import { CustomerHeader } from './CustomerHeader'
import { HeaderBrandingContext } from './headerBranding'
import type { HeaderBranding } from './headerBranding'

// Mobile-first column: the Figma frames are 390px wide, so on larger screens
// the app is centered in a phone-width strip.
// `branded` shows the restaurant header; screens without a known restaurant use the ResolveX one.
export function CustomerLayout({ branded = true }: { branded?: boolean }) {
  // Set by the QR form from the branch the API returns. Case screens use the default until
  // ticket-service can tell us the branch of a case.
  const [branding, setBranding] = useState<HeaderBranding | null>(null)
  const context = useMemo(() => ({ setBranding }), [])
  const shown = branding ?? { title: mockBranding.restaurant, subtitle: mockBranding.location }

  return (
    <HeaderBrandingContext.Provider value={context}>
      <div className="min-h-screen bg-muted">
        <div className="mx-auto flex min-h-screen w-full max-w-[430px] flex-col bg-canvas sm:border-x sm:border-line">
          {branded ? <CustomerHeader title={shown.title} subtitle={shown.subtitle} /> : <BrandHeader />}
          <main className="flex flex-1 flex-col">
            <Outlet />
          </main>
        </div>
      </div>
    </HeaderBrandingContext.Provider>
  )
}
