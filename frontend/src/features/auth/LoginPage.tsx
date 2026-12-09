import { useTranslation } from 'react-i18next'

// Login and sign-up.
export function LoginPage() {
  const { t } = useTranslation()
  return <section><h1>{t('auth.title')}</h1></section>
}
