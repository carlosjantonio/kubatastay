import { useTranslation } from 'react-i18next'
import { ApiError } from '../../shared/api/client'

export function useErrorMessage() {
  const { t } = useTranslation()
  return (error: unknown) => {
    const code = error instanceof ApiError ? error.code : 'unknown'
    return t(`errors.${code}`, { defaultValue: t('errors.unknown') })
  }
}
