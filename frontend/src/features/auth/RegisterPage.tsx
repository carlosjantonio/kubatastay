import { useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router'
import { ApiError } from '../../shared/api/client'
import { useAuth } from './AuthContext'
import type { RegisterInput } from './types'
import { useErrorMessage } from './useErrorMessage'

const EMPTY: RegisterInput = { fullName: '', email: '', phone: '', password: '', accountType: 'GUEST' }

export function RegisterPage() {
  const { t } = useTranslation()
  const { register } = useAuth()
  const navigate = useNavigate()
  // Where the visitor was going; kept through login and phone verification.
  const { state } = useLocation()
  const errorMessage = useErrorMessage()
  // "List your place" in the menu leads here
  const [params] = useSearchParams()
  const [form, setForm] = useState<RegisterInput>(() => ({ ...EMPTY, accountType: params.get('as') === 'host' ? 'HOST' : 'GUEST' }))
  const [error, setError] = useState<string | null>(null)
  const [fields, setFields] = useState<Record<string, string>>({})
  const [busy, setBusy] = useState(false)

  const set = <K extends keyof RegisterInput>(key: K, value: RegisterInput[K]) =>
    setForm((current) => ({ ...current, [key]: value }))

  async function submit(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    setError(null)
    setFields({})
    try {
      await register(form)
      navigate('/verify-phone', { replace: true, state })
    } catch (e) {
      setError(errorMessage(e))
      if (e instanceof ApiError) setFields(e.fields)
    } finally {
      setBusy(false)
    }
  }

  const invalid = (name: string) => (fields[name] ? <span className="field-error">{t('errors.field')}</span> : null)

  return (
    <section className="auth-card">
      <h1>{t('auth.registerTitle')}</h1>
      <form onSubmit={submit} className="form">
        <fieldset className="account-type">
          <legend>{t('auth.accountType')}</legend>
          {(['GUEST', 'HOST', 'PROPERTY_MANAGER'] as const).map((type) => (
            <label key={type} className="radio">
              <input
                type="radio"
                name="accountType"
                checked={form.accountType === type}
                onChange={() => set('accountType', type)}
              />
              {t(`auth.types.${type}`)}
            </label>
          ))}
        </fieldset>
        <label>
          {t('auth.fullName')}
          <input value={form.fullName} onChange={(e) => set('fullName', e.target.value)} autoComplete="name" required />
          {invalid('fullName')}
        </label>
        <label>
          {t('auth.email')}
          <input type="email" value={form.email} onChange={(e) => set('email', e.target.value)} autoComplete="email" required />
          {invalid('email')}
        </label>
        <label>
          {t('auth.phone')}
          <input
            type="tel"
            value={form.phone}
            onChange={(e) => set('phone', e.target.value)}
            placeholder="923 456 789"
            autoComplete="tel"
            required
          />
          {invalid('phone')}
        </label>
        <label>
          {t('auth.password')}
          <input
            type="password"
            value={form.password}
            onChange={(e) => set('password', e.target.value)}
            autoComplete="new-password"
            minLength={8}
            required
          />
          <span className="hint">{t('auth.passwordHint')}</span>
        </label>
        {error && <p className="error" role="alert">{error}</p>}
        <button type="submit" disabled={busy}>{t('auth.register')}</button>
      </form>
      <p>
        {t('auth.haveAccount')} <Link to="/login" state={state}>{t('auth.login')}</Link>
      </p>
    </section>
  )
}
