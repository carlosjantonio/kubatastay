import { useTranslation } from 'react-i18next'
import { Link, Outlet } from 'react-router'

export function Layout() {
  const { t, i18n } = useTranslation()
  const nextLanguage = i18n.language === 'en' ? 'pt-AO' : 'en'

  return (
    <div className="layout">
      <header className="header">
        <Link to="/" className="brand">{t('app.name')}</Link>
        <nav className="nav">
          <Link to="/">{t('nav.search')}</Link>
          <Link to="/host">{t('nav.host')}</Link>
          <Link to="/login">{t('nav.login')}</Link>
          <button type="button" onClick={() => void i18n.changeLanguage(nextLanguage)}>
            {nextLanguage === 'en' ? 'EN' : 'PT'}
          </button>
        </nav>
      </header>
      <main className="main">
        <Outlet />
      </main>
    </div>
  )
}
