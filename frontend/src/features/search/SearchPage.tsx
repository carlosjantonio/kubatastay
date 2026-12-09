import { useTranslation } from 'react-i18next'
import { ApiStatus } from '../../shared/components/ApiStatus'

export function SearchPage() {
  const { t } = useTranslation()
  return (
    <section>
      <h1>{t('search.title')}</h1>
      <p>{t('app.tagline')}</p>
      <input type="search" placeholder={t('search.placeholder')} />
      <ApiStatus />
    </section>
  )
}
