import { useTranslation } from 'react-i18next'

// Admin: listing approval, host verification, disputes, plans.
export function AdminPage() {
  const { t } = useTranslation()
  return <section><h1>{t('admin.title')}</h1></section>
}
