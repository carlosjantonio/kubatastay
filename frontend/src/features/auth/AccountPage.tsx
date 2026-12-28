import { useState, type FormEvent, type ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { chooseLanguage } from '../../app/i18n'
import { ApiError, apiPut } from '../../shared/api/client'
import { useAuth } from './AuthContext'
import type { User } from './types'
import { useErrorMessage } from './useErrorMessage'

type Status = { ok: boolean; text: string } | null

/** Runs one form's request and keeps its own busy flag, message and bad fields. */
function useSubmit() {
  const errorMessage = useErrorMessage()
  const [busy, setBusy] = useState(false)
  const [status, setStatus] = useState<Status>(null)
  const [fields, setFields] = useState<Record<string, string>>({})

  async function run(step: () => Promise<string>) {
    setBusy(true)
    setStatus(null)
    setFields({})
    try {
      setStatus({ ok: true, text: await step() })
    } catch (e) {
      if (e instanceof ApiError) setFields(e.fields)
      setStatus({ ok: false, text: errorMessage(e) })
    } finally {
      setBusy(false)
    }
  }

  return { busy, status, fields, run, fail: (text: string) => setStatus({ ok: false, text }) }
}

function Message({ status }: { status: Status }) {
  return status && <p className={status.ok ? 'success' : 'error'} role={status.ok ? 'status' : 'alert'}>{status.text}</p>
}

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="account-section">
      <h2>{title}</h2>
      {children}
    </section>
  )
}

/** The signed-in person's name, language, email, phone and password. */
export function AccountPage() {
  const { t } = useTranslation()
  const { user } = useAuth()
  if (!user) return null
  return (
    <div className="editor account">
      <h1>{t('account.title')}</h1>
      <ProfileForm user={user} />
      <EmailForm user={user} />
      <PhoneForm user={user} />
      <PasswordForm user={user} />
    </div>
  )
}

function ProfileForm({ user }: { user: User }) {
  const { t, i18n } = useTranslation()
  const { refresh } = useAuth()
  const { busy, status, fields, run } = useSubmit()
  const [fullName, setFullName] = useState(user.fullName)
  const [locale, setLocale] = useState(user.locale)

  const save = (event: FormEvent) => {
    event.preventDefault()
    void run(async () => {
      const saved = await apiPut<User>('/api/v1/me/profile', { fullName, locale })
      await refresh()
      setFullName(saved.fullName)
      if (user.locale !== saved.locale) await chooseLanguage(saved.locale)
      // i18n.t, not t: t still speaks the language this form was drawn in.
      return i18n.t('account.saved')
    })
  }

  return (
    <Section title={t('account.profile')}>
      <form className="form" onSubmit={save}>
        <label>
          {t('auth.fullName')}
          <input value={fullName} onChange={(e) => setFullName(e.target.value)} required maxLength={120} autoComplete="name" aria-invalid={fields.fullName ? true : undefined} />
        </label>
        <label>
          {t('account.language')}
          <select value={locale} onChange={(e) => setLocale(e.target.value)}>
            <option value="pt-AO" lang="pt-AO">Português</option>
            <option value="en" lang="en">English</option>
          </select>
          <span className="hint">{t('account.languageHint')}</span>
        </label>
        <div className="actions">
          <button type="submit" disabled={busy}>{t('host.save')}</button>
        </div>
        <Message status={status} />
      </form>
    </Section>
  )
}

function EmailForm({ user }: { user: User }) {
  const { t } = useTranslation()
  const { refresh } = useAuth()
  const { busy, status, fields, run } = useSubmit()
  const [email, setEmail] = useState(user.email)
  const [currentPassword, setCurrentPassword] = useState('')

  const save = (event: FormEvent) => {
    event.preventDefault()
    void run(async () => {
      const saved = await apiPut<User>('/api/v1/me/email', { email, currentPassword })
      await refresh()
      setCurrentPassword('')
      return t('account.emailSaved', { email: saved.email })
    })
  }

  return (
    <Section title={t('auth.email')}>
      <form className="form" onSubmit={save}>
        <label>
          {t('account.newEmail')}
          <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} required maxLength={254} autoComplete="email" aria-invalid={fields.email ? true : undefined} />
          <span className="hint">{t('account.emailHint')}</span>
        </label>
        <CurrentPassword value={currentPassword} onChange={setCurrentPassword} />
        <div className="actions">
          <button type="submit" disabled={busy || email.trim() === user.email}>{t('account.changeEmail')}</button>
        </div>
        <Message status={status} />
      </form>
    </Section>
  )
}

function PhoneForm({ user }: { user: User }) {
  const { t } = useTranslation()
  const { refresh } = useAuth()
  const { busy, status, fields, run } = useSubmit()
  const [phone, setPhone] = useState(user.phone)
  const [currentPassword, setCurrentPassword] = useState('')

  const save = (event: FormEvent) => {
    event.preventDefault()
    void run(async () => {
      const saved = await apiPut<User>('/api/v1/me/phone', { phone, currentPassword })
      await refresh()
      setPhone(saved.phone)
      setCurrentPassword('')
      return t('account.phoneSaved')
    })
  }

  return (
    <Section title={t('auth.phone')}>
      <p>
        {user.phoneVerified ? (
          <span className="badge badge-approved">{t('account.phoneVerified')}</span>
        ) : (
          <>
            <span className="badge badge-pending_review">{t('account.phoneNotVerified')}</span>{' '}
            <Link to="/verify-phone" state={{ from: '/account' }}>{t('verify.bannerLink')}</Link>
          </>
        )}
      </p>
      <form className="form" onSubmit={save}>
        <label>
          {t('account.newPhone')}
          <input type="tel" value={phone} onChange={(e) => setPhone(e.target.value)} required autoComplete="tel" aria-invalid={fields.phone ? true : undefined} />
          <span className="hint">{t('account.phoneHint')}</span>
        </label>
        <CurrentPassword value={currentPassword} onChange={setCurrentPassword} />
        <div className="actions">
          <button type="submit" disabled={busy || phone.replace(/[\s().-]/g, '') === user.phone}>{t('account.changePhone')}</button>
        </div>
        <Message status={status} />
      </form>
    </Section>
  )
}

function PasswordForm({ user }: { user: User }) {
  const { t } = useTranslation()
  const { busy, status, fields, run, fail } = useSubmit()
  const [currentPassword, setCurrentPassword] = useState('')
  const [newPassword, setNewPassword] = useState('')
  const [repeat, setRepeat] = useState('')
  const minLength = user.roles.includes('ADMIN') ? 12 : 8

  const save = (event: FormEvent) => {
    event.preventDefault()
    if (newPassword !== repeat) {
      fail(t('account.passwordsDiffer'))
      return
    }
    void run(async () => {
      await apiPut('/api/v1/me/password', { currentPassword, newPassword })
      setCurrentPassword('')
      setNewPassword('')
      setRepeat('')
      return t('account.passwordSaved')
    })
  }

  return (
    <Section title={t('auth.password')}>
      <form className="form" onSubmit={save}>
        <CurrentPassword value={currentPassword} onChange={setCurrentPassword} />
        <div className="grid-2">
          <label>
            {t('account.newPassword')}
            <input type="password" value={newPassword} onChange={(e) => setNewPassword(e.target.value)} required minLength={minLength} maxLength={72} autoComplete="new-password" aria-invalid={fields.newPassword ? true : undefined} />
            <span className="hint">{t('account.passwordHint', { count: minLength })}</span>
          </label>
          <label>
            {t('account.repeatPassword')}
            <input type="password" value={repeat} onChange={(e) => setRepeat(e.target.value)} required maxLength={72} autoComplete="new-password" />
          </label>
        </div>
        <div className="actions">
          <button type="submit" disabled={busy}>{t('account.changePassword')}</button>
        </div>
        <Message status={status} />
      </form>
    </Section>
  )
}

function CurrentPassword({ value, onChange }: { value: string; onChange: (value: string) => void }) {
  const { t } = useTranslation()
  return (
    <label>
      {t('account.currentPassword')}
      <input type="password" value={value} onChange={(e) => onChange(e.target.value)} required autoComplete="current-password" />
    </label>
  )
}
