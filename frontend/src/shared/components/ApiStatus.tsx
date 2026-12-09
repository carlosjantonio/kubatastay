import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { apiGet } from '../api/client'

export function ApiStatus() {
  const { t } = useTranslation()
  const [ok, setOk] = useState<boolean | null>(null)

  useEffect(() => {
    apiGet<{ status: string }>('/api/v1/public/ping')
      .then((body) => setOk(body.status === 'ok'))
      .catch(() => setOk(false))
  }, [])

  if (ok === null) return null
  return <p className="api-status">{ok ? t('api.ok') : t('api.down')}</p>
}
