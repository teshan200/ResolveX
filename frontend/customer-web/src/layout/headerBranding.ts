import { createContext, useContext, useEffect } from 'react'

// What the restaurant header shows. Screens that know their branch (the QR form) set it;
// everything else falls back to the default in CustomerLayout.
export interface HeaderBranding {
  title: string
  /** Second line, with a map pin. Left out when there is nothing to say. */
  subtitle?: string
  /** Shows grey placeholders instead of text while the branch is still being loaded. */
  loading?: boolean
}

interface HeaderBrandingContextValue {
  setBranding: (branding: HeaderBranding | null) => void
}

export const HeaderBrandingContext = createContext<HeaderBrandingContextValue>({
  setBranding: () => {},
})

/** Shows this branding in the header while the calling screen is mounted. Pass null to keep the default. */
export function useHeaderBranding(branding: HeaderBranding | null) {
  const { setBranding } = useContext(HeaderBrandingContext)
  const title = branding?.title
  const subtitle = branding?.subtitle
  const loading = branding?.loading
  const active = branding !== null

  useEffect(() => {
    setBranding(active ? { title: title ?? '', subtitle, loading } : null)
    return () => setBranding(null)
  }, [setBranding, active, title, subtitle, loading])
}
