import { useTranslation } from 'react-i18next'
import { Link, Outlet, useLocation } from 'react-router'
import { useAuth } from '../features/auth/AuthContext'
import { Header } from './Header'

export function Layout() {
  const { t } = useTranslation()
  const { user } = useAuth()
  // The search page puts the header on top of its photos itself
  const isHome = useLocation().pathname === '/'

  return (
    <div className="layout">
      {user && !user.phoneVerified && (
        <p className="banner">
          {t('verify.banner')} <Link to="/verify-phone">{t('verify.bannerLink')}</Link>
        </p>
      )}
      {!isHome && <Header />}
      <main className={isHome ? 'home' : 'main'}>
        <Outlet />
      </main>
    </div>
  )
}
