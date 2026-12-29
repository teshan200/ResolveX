import { useEffect, useState } from 'react'
import { useLocation } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'
import { getCompanies } from '../services/companyService'
import { getMyBranch, listBranches } from '../services/orgService'
import type { NavArea } from './navigation'

const initialsOf = (name: string) =>
  name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0].toUpperCase())
    .join('')

/**
 * A Super Admin gets their own name and the real number of companies.
 *
 * The area with the signed-in person's real details: their name and company (tenant-service, GET /me), plus the
 * branch of a Branch Manager or the number of branches for a Tenant Admin (org-service). Other areas are returned
 * as they are.
 */
export function useAreaDetails(area: NavArea): NavArea {
  const auth = useAuth()
  const { pathname } = useLocation()
  const isBranch = area.basePath === '/branch'
  const isTenant = area.basePath === '/tenant'
  const isPlatform = area.basePath === '/super-admin'
  const [companyCount, setCompanyCount] = useState<number | null>(null)
  const [branchName, setBranchName] = useState<string | null>(null)
  const [branchCount, setBranchCount] = useState<number | null>(null)

  useEffect(() => {
    if (!isBranch) return
    getMyBranch()
      .then((branch) => setBranchName(branch.name))
      .catch(() => setBranchName('No branch assigned'))
  }, [isBranch])

  // Read again on each page change, so the number follows branches that were just added.
  useEffect(() => {
    if (!isTenant) return
    listBranches({ pageSize: 1 })
      .then((list) => setBranchCount(list.counts.all))
      .catch(() => setBranchCount(null))
  }, [isTenant, pathname])

  // Read again on each page change, so the number follows companies that were just deleted or registered.
  useEffect(() => {
    if (!isPlatform) return
    getCompanies({ search: '', filter: 'All', page: 1 })
      .then((list) => setCompanyCount(list.counts.All))
      .catch(() => setCompanyCount(null))
  }, [isPlatform, pathname])

  if (!isBranch && !isTenant && !isPlatform) return area

  const me = auth.status === 'ready' ? auth.me : null
  const person = me?.name || me?.email || 'Loading…'
  const company = me?.tenant?.name

  if (isPlatform) {
    return {
      ...area,
      user: { ...area.user, initials: me ? initialsOf(person) : '', name: person },
      sections: area.sections.map((section) => ({
        ...section,
        items: section.items.map((item) =>
          item.path === 'companies' ? { ...item, count: companyCount ?? undefined } : item,
        ),
      })),
    }
  }

  const workspaceName = isBranch ? (branchName ?? 'Loading…') : (company ?? 'Loading…')
  const initialsSource = isBranch ? branchName : company
  const subtitle = isBranch
    ? (company ?? '')
    : branchCount === null
      ? ''
      : `${branchCount} ${branchCount === 1 ? 'branch' : 'branches'}`

  return {
    ...area,
    workspace: {
      ...area.workspace,
      initials: initialsSource ? initialsOf(initialsSource) : '',
      name: workspaceName,
      subtitle,
    },
    user: { ...area.user, initials: me ? initialsOf(person) : '', name: person },
    // Breadcrumbs that start with the workspace name follow it too.
    sections: area.sections.map((section) => ({
      ...section,
      items: section.items.map((item) =>
        item.crumb[0] === area.workspace.name ? { ...item, crumb: [workspaceName, item.crumb[1]] } : item,
      ),
    })),
  }
}
