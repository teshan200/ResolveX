import { useState } from 'react'
import { Outlet, useLocation } from 'react-router-dom'
import { Sidebar } from './Sidebar'
import { SubscriptionBanner } from './SubscriptionBanner'
import { TopBar } from './TopBar'
import { BreadcrumbContext } from './breadcrumb'
import { navItems } from './navigation'
import type { NavArea } from './navigation'
import { useAreaDetails } from './useAreaDetails'

export function AppLayout({ area: baseArea }: { area: NavArea }) {
  const area = useAreaDetails(baseArea)
  const { pathname } = useLocation()
  const [crumbOverride, setCrumbOverride] = useState<string[] | null>(null)
  // Detail pages (e.g. a single complaint) sit under their list's path, so match by prefix.
  const current = navItems(area).find((item) => pathname.startsWith(`${area.basePath}/${item.path}`))

  return (
    <div className="flex min-h-screen bg-canvas">
      <Sidebar area={area} />
      <div className="flex min-w-0 flex-1 flex-col">
        <TopBar
          crumb={crumbOverride ?? current?.crumb ?? []}
          initials={area.user.initials}
          // There are no platform notifications yet, so no sample number is shown.
          notifications={area.basePath === '/super-admin' ? 0 : undefined}
        />
        <SubscriptionBanner />
        <main className="flex-1 p-8">
          <BreadcrumbContext.Provider value={setCrumbOverride}>
            <Outlet />
          </BreadcrumbContext.Provider>
        </main>
      </div>
    </div>
  )
}
