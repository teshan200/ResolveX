import { useEffect, useState } from 'react'
import { useAuth } from '../auth/useAuth'
import { getMyBranch } from '../services/orgService'
import type { NavArea } from './navigation'

const initialsOf = (name: string) =>
  name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0].toUpperCase())
    .join('')

/**
 * The area with the signed-in Branch Manager's real details: their branch (org-service), and their name and company
 * (tenant-service, GET /me). Other areas are returned as they are.
 */
export function useAreaDetails(area: NavArea): NavArea {
  const auth = useAuth()
  const isBranch = area.basePath === '/branch'
  const [branchName, setBranchName] = useState<string | null>(null)

  useEffect(() => {
    if (!isBranch) return
    getMyBranch()
      .then((branch) => setBranchName(branch.name))
      .catch(() => setBranchName('No branch assigned'))
  }, [isBranch])

  if (!isBranch) return area

  const me = auth.status === 'ready' ? auth.me : null
  const branch = branchName ?? 'Loading…'
  const person = me?.name || me?.email || 'Loading…'

  return {
    ...area,
    workspace: {
      ...area.workspace,
      initials: branchName ? initialsOf(branchName) : '',
      name: branch,
      subtitle: me?.tenant?.name ?? '',
    },
    user: { ...area.user, initials: me ? initialsOf(person) : '', name: person },
    // Breadcrumbs that start with the branch name follow it too.
    sections: area.sections.map((section) => ({
      ...section,
      items: section.items.map((item) =>
        item.crumb[0] === area.workspace.name ? { ...item, crumb: [branch, item.crumb[1]] } : item,
      ),
    })),
  }
}
