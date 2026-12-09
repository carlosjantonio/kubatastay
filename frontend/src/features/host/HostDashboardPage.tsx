import { useTranslation } from 'react-i18next'

// Owner dashboard: listings, requests to confirm, bookings and subscription.
export function HostDashboardPage() {
  const { t } = useTranslation()
  return <section><h1>{t('host.title')}</h1></section>
}
