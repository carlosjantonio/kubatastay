import { useTranslation } from 'react-i18next'
import { Link, Outlet } from 'react-router'
import { useAuth } from '../features/auth/AuthContext'
import { MessagesLink } from '../features/messaging/MessagesLink'

export function Layout() {
  const { t, i18n } = useTranslation()
  const { user, logout } = useAuth()
  const nextLanguage = i18n.language === 'en' ? 'pt-AO' : 'en'
  const isOwner = user?.roles.some((role) => role === 'HOST' || role === 'PROPERTY_MANAGER')

  return (
    <div className="layout">
      <header className="header">
        <Link to="/" className="brand">{t('app.name')}</Link>
        <nav className="nav">
          <Link to="/">{t('nav.search')}</Link>
          {user && <Link to="/bookings">{t('nav.trips')}</Link>}
          {user && <MessagesLink />}
          {isOwner && <Link to="/host">{t('nav.dashboard')}</Link>}
          {isOwner && <Link to="/host/bookings">{t('nav.received')}</Link>}
          {user?.roles.includes('ADMIN') && <Link to="/admin">{t('nav.admin')}</Link>}
          {user ? (
            <>
              <span className="who">{user.fullName.split(' ')[0]}</span>
              <button type="button" className="link" onClick={logout}>{t('nav.logout')}</button>
            </>
          ) : (
            <Link to="/login">{t('nav.login')}</Link>
          )}
          <button type="button" className="link" onClick={() => void i18n.changeLanguage(nextLanguage)}>
            {nextLanguage === 'en' ? 'EN' : 'PT'}
          </button>
        </nav>
      </header>
      {user && !user.phoneVerified && (
        <p className="banner">
          {t('verify.banner')} <Link to="/verify-phone">{t('verify.bannerLink')}</Link>
        </p>
      )}
      <main className="main">
        <Outlet />
      </main>
    </div>
  )
}
