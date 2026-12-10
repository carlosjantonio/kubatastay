import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { apiGet } from '../../shared/api/client'
import type { Verification } from './types'

/** Reminds an owner of the documents; nothing once they are approved. */
export function VerificationNotice() {
  const { t } = useTranslation()
  const [verification, setVerification] = useState<Verification | null>(null)
  useEffect(() => {
    // A reminder only; the page behind the link shows errors
    apiGet<Verification>('/api/v1/host/verification').then(setVerification).catch(() => {})
  }, [])

  if (!verification || verification.status === 'APPROVED') return null
  if (verification.status === 'PENDING') return <p className="notice">{t('verification.explain.PENDING')}</p>
  return (
    <p className="notice warning">
      {t(`verification.explain.${verification.status ?? 'NONE'}`)}{' '}
      <Link to="/host/verification">{t('verification.send')}</Link>
    </p>
  )
}
