import { useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { useLocation, useNavigate } from 'react-router'
import { apiPost } from '../../shared/api/client'
import { useAuth } from './AuthContext'
import { useErrorMessage } from './useErrorMessage'

export function VerifyPhonePage() {
  const { t } = useTranslation()
  const { user, refresh } = useAuth()
  const navigate = useNavigate()
  const next = (useLocation().state as { from?: string } | null)?.from ?? '/'
  const errorMessage = useErrorMessage()
  const [sent, setSent] = useState(false)
  const [code, setCode] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  if (user?.phoneVerified) {
    return (
      <section className="auth-card">
        <h1>{t('verify.title')}</h1>
        <p>{t('verify.done')}</p>
      </section>
    )
  }

  async function run(action: () => Promise<void>) {
    setBusy(true)
    setError(null)
    try {
      await action()
    } catch (e) {
      setError(errorMessage(e))
    } finally {
      setBusy(false)
    }
  }

  const sendCode = () =>
    run(async () => {
      await apiPost('/api/v1/me/phone/send-code')
      setSent(true)
    })

  const verify = (event: FormEvent) => {
    event.preventDefault()
    void run(async () => {
      await apiPost('/api/v1/me/phone/verify', { code })
      await refresh()
      navigate(next, { replace: true })
    })
  }

  return (
    <section className="auth-card">
      <h1>{t('verify.title')}</h1>
      <p>{t('verify.intro', { phone: user?.phone })}</p>
      {sent ? (
        <form onSubmit={verify} className="form">
          <label>
            {t('verify.code')}
            <input
              value={code}
              onChange={(e) => setCode(e.target.value.replace(/\D/g, '').slice(0, 6))}
              inputMode="numeric"
              autoComplete="one-time-code"
              required
            />
          </label>
          {error && <p className="error" role="alert">{error}</p>}
          <button type="submit" disabled={busy || code.length !== 6}>{t('verify.confirm')}</button>
          <button type="button" className="link" onClick={() => void sendCode()} disabled={busy}>
            {t('verify.resend')}
          </button>
        </form>
      ) : (
        <div className="form">
          {error && <p className="error" role="alert">{error}</p>}
          <button type="button" onClick={() => void sendCode()} disabled={busy}>{t('verify.send')}</button>
          <button type="button" className="link" onClick={() => navigate(next)}>{t('verify.later')}</button>
        </div>
      )}
    </section>
  )
}
