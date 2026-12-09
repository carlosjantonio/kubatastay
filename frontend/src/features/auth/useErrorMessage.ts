import { useCallback } from 'react'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../shared/api/client'

/** Turns an API error code into a translated message. Stable between renders. */
export function useErrorMessage() {
  const { t } = useTranslation()
  return useCallback(
    (error: unknown) => {
      const code = error instanceof ApiError ? error.code : 'unknown'
      return t(`errors.${code}`, { defaultValue: t('errors.unknown') })
    },
    [t],
  )
}
