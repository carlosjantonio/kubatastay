import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, NavLink, useLocation } from 'react-router'
import { useAuth } from '../features/auth/AuthContext'
import { MessagesLink } from '../features/messaging/MessagesLink'
import { chooseLanguage } from './i18n'

/** The logo and menu. `over` is for the search page, where they lie on top of a photo. */
export function Header({ over = false }: { over?: boolean }) {
  const { t, i18n } = useTranslation()
  const { user, logout } = useAuth()
  const { pathname } = useLocation()
  const [open, setOpen] = useState(false)
  const nextLanguage = i18n.language === 'en' ? 'pt-AO' : 'en'
  const isOwner = user?.roles.some((role) => role === 'HOST' || role === 'PROPERTY_MANAGER')

  // eslint-disable-next-line react-hooks/set-state-in-effect
  useEffect(() => setOpen(false), [pathname])

  const language = (
    <button
      type="button"
      className="language"
      lang={nextLanguage}
      aria-label={nextLanguage === 'en' ? 'Switch to English' : 'Mudar para português'}
      onClick={() => void chooseLanguage(nextLanguage)}
    >
      {nextLanguage === 'en' ? 'EN' : 'PT'}
    </button>
  )

  return (
    <header className={over ? 'header over' : 'header'}>
      <Link to="/" className="brand">
        <svg width="34" height="34" viewBox="0 0 34 34" aria-hidden="true">
          <path className="roof" d="M17 2L33 17H1z" />
          <path className="wall" d="M5 19h24v13H5z" />
          <path className="door" d="M17 21l5 5.5V32H12v-5.5z" />
        </svg>
        {t('app.name')}
      </Link>
      {user ? (
        <>
          <button type="button" className="menu-button" aria-expanded={open} aria-controls="menu" onClick={() => setOpen(!open)}>
            {t('nav.menu')}
          </button>
          <nav id="menu" className={open ? 'nav menu open' : 'nav menu'}>
            {!over && <NavLink to="/" end>{t('nav.search')}</NavLink>}
            <NavLink to="/bookings">{t('nav.trips')}</NavLink>
            <MessagesLink />
            {isOwner && <NavLink to="/host" end>{t('nav.dashboard')}</NavLink>}
            {isOwner && <NavLink to="/host/bookings">{t('nav.received')}</NavLink>}
            {user.roles.includes('ADMIN') && <NavLink to="/admin">{t('nav.admin')}</NavLink>}
            <NavLink to="/account">{user.fullName.split(' ')[0]}</NavLink>
            <button type="button" className="nav-button" onClick={logout}>{t('nav.logout')}</button>
            {language}
          </nav>
        </>
      ) : (
        <nav className="nav">
          {!over && <NavLink to="/" end>{t('nav.search')}</NavLink>}
          <Link to="/register?as=host">{t('nav.host')}</Link>
          <NavLink to="/login">{t('nav.login')}</NavLink>
          {language}
        </nav>
      )}
    </header>
  )
}
