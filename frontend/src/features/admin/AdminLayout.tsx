import { useCallback, useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { NavLink, Outlet } from 'react-router'
import { apiGet } from '../../shared/api/client'
import type { Overview } from './types'
import type { AdminContext } from './useAdminData'

const TABS: { to: string; key: string; waiting?: keyof Overview }[] = [
  { to: '/admin', key: 'listings', waiting: 'pendingListings' },
  { to: '/admin/verifications', key: 'verifications', waiting: 'pendingVerifications' },
  { to: '/admin/disputes', key: 'disputes', waiting: 'openDisputes' },
  { to: '/admin/bookings', key: 'bookings' },
  { to: '/admin/owners', key: 'owners' },
  { to: '/admin/email', key: 'email' },
]

/** The admin pages, each with the number of things waiting. */
export function AdminLayout() {
  const { t } = useTranslation()
  const [overview, setOverview] = useState<Overview | null>(null)

  const recount = useCallback(() => {
    // Only the numbers on the tabs; every page shows its own errors
    apiGet<Overview>('/api/v1/admin/overview').then(setOverview).catch(() => {})
  }, [])
  useEffect(recount, [recount])

  return (
    <section>
      <h1>{t('admin.title')}</h1>
      <nav className="tabs">
        {TABS.map(({ to, key, waiting }) => {
          const count = waiting && overview?.[waiting]
          return (
            <NavLink key={to} to={to} end={to === '/admin'}>
              {t(`admin.tabs.${key}`)}
              {!!count && <span className="count">{count}</span>}
            </NavLink>
          )
        })}
      </nav>
      <Outlet context={{ recount } satisfies AdminContext} />
    </section>
  )
}
