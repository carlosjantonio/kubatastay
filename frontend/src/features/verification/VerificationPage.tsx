import { useEffect, useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { apiGet, apiPost } from '../../shared/api/client'
import { useErrorMessage } from '../auth/useErrorMessage'
import type { Verification } from './types'

const ACCEPT = 'image/jpeg,image/png,image/webp,application/pdf'
const MAX_BYTES = 10 * 1024 * 1024

/** Where an owner sends an identity document and proof that they may rent the place out. */
export function VerificationPage() {
  const { t } = useTranslation()
  const errorMessage = useErrorMessage()
  const [verification, setVerification] = useState<Verification | null>(null)
  const [idType, setIdType] = useState('BI')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    apiGet<Verification>('/api/v1/host/verification').then(setVerification).catch((e) => setError(errorMessage(e)))
  }, [errorMessage])

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    if ([form.get('id'), form.get('proof')].some((file) => file instanceof File && file.size > MAX_BYTES)) {
      setError(t('errors.verification.file.tooLarge'))
      return
    }
    setBusy(true)
    setError(null)
    try {
      setVerification(await apiPost<Verification>('/api/v1/host/verification', form))
    } catch (e) {
      setError(errorMessage(e))
    } finally {
      setBusy(false)
    }
  }

  const status = verification?.status
  return (
    <section className="booking-page">
      <p><Link to="/host">← {t('nav.dashboard')}</Link></p>
      <h1>{t('verification.title')}</h1>
      {verification && <p className="notice">{t(`verification.explain.${status ?? 'NONE'}`)}</p>}
      {status === 'REJECTED' && <p>{t('booking.reason')}: {verification?.rejectionReason}</p>}
      {error && <p className="error" role="alert">{error}</p>}
      {verification && status !== 'PENDING' && status !== 'APPROVED' && (
        <form className="form log-booking" onSubmit={(e) => void submit(e)}>
          <label>
            {t('verification.idType')}
            <select name="idType" value={idType} onChange={(e) => setIdType(e.target.value)}>
              {['BI', 'PASSPORT'].map((type) => <option key={type} value={type}>{t(`verification.idTypes.${type}`)}</option>)}
            </select>
          </label>
          <label>
            {t(`verification.idTypes.${idType}`)}
            <input type="file" name="id" accept={ACCEPT} required />
            <span className="hint">{t(`verification.idHint.${idType}`)}</span>
          </label>
          <label>
            {t('verification.proof')}
            <input type="file" name="proof" accept={ACCEPT} required />
            <span className="hint">{t('verification.proofHint')}</span>
          </label>
          <p className="hint">{t('verification.private')}</p>
          <button type="submit" disabled={busy}>{t('verification.send')}</button>
        </form>
      )}
    </section>
  )
}
