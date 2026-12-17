import { useEffect, useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { ApiError, apiGet, apiPost, apiPut } from '../../shared/api/client'
import { useAuth } from '../auth/AuthContext'
import { useErrorMessage } from '../auth/useErrorMessage'
import type { MailSecurity, MailSettings } from './types'

const SECURITY: MailSecurity[] = ['STARTTLS', 'SSL', 'NONE']
const USUAL_PORT: Partial<Record<MailSecurity, string>> = { STARTTLS: '587', SSL: '465' }

type Form = Omit<MailSettings, 'port' | 'passwordSet' | 'savedAt'> & { port: string; password: string }

function toForm(s: MailSettings): Form {
  return { host: s.host, port: String(s.port), security: s.security, username: s.username, password: '', fromName: s.fromName, fromAddress: s.fromAddress }
}

/** The SMTP server the app sends email through, and the address it comes from. */
export function AdminEmailPage() {
  const { t, i18n } = useTranslation()
  const errorMessage = useErrorMessage()
  const { user } = useAuth()
  const [saved, setSaved] = useState<MailSettings | null>(null)
  const [form, setForm] = useState<Form | null>(null)
  const [testTo, setTestTo] = useState(user?.email ?? '')
  const [busy, setBusy] = useState(false)
  const [status, setStatus] = useState<{ ok: boolean; text: string } | null>(null)
  const [fields, setFields] = useState<Record<string, string>>({})

  useEffect(() => {
    apiGet<MailSettings>('/api/v1/admin/mail-settings')
      .then((s) => { setSaved(s); setForm(toForm(s)) })
      .catch((e) => setStatus({ ok: false, text: errorMessage(e) }))
  }, [errorMessage])

  if (!form || !saved) return status && <p className="error" role="alert">{status.text}</p>

  const keepsPassword = saved.passwordSet && form.username.trim() !== '' && form.username.trim() === saved.username
  const body = { ...form, port: Number(form.port), username: form.username.trim(), password: form.password || null }

  const field = (key: keyof Form) => ({
    value: form[key],
    'aria-invalid': fields[key] ? true : undefined,
    onChange: (e: { target: { value: string } }) => setForm((f) => f && { ...f, [key]: e.target.value }),
  })
  const fieldError = (key: string) => fields[key] && <span className="field-error">{t('errors.field')}</span>

  function changeSecurity(security: MailSecurity) {
    setForm((f) => f && {
      ...f,
      security,
      // Follow the usual port unless someone typed another one
      port: f.port === (USUAL_PORT[f.security] ?? f.port) && USUAL_PORT[security] ? USUAL_PORT[security] : f.port,
    })
  }

  async function run(step: () => Promise<string>) {
    setBusy(true)
    setStatus(null)
    setFields({})
    try {
      setStatus({ ok: true, text: await step() })
    } catch (e) {
      if (e instanceof ApiError) {
        setFields(Object.fromEntries(Object.entries(e.fields).map(([k, v]) => [k.replace(/^settings\./, ''), v])))
      }
      const reason = e instanceof ApiError && e.code === 'mail.sendFailed' ? ` ${e.message}` : ''
      setStatus({ ok: false, text: errorMessage(e) + reason })
    } finally {
      setBusy(false)
    }
  }

  const save = (event: FormEvent) => {
    event.preventDefault()
    void run(async () => {
      const s = await apiPut<MailSettings>('/api/v1/admin/mail-settings', body)
      setSaved(s)
      setForm(toForm(s))
      return t('admin.mail.saved')
    })
  }

  const sendTest = () => void run(async () => {
    await apiPost('/api/v1/admin/mail-settings/test', { settings: body, to: testTo.trim() })
    return t('admin.mail.testSent', { to: testTo.trim() })
  })

  return (
    <form className="form editor mail-settings" onSubmit={save}>
      <p className="hint">
        {saved.savedAt
          ? t('admin.mail.savedAt', { when: new Date(saved.savedAt).toLocaleString(i18n.language) })
          : t('admin.mail.fromEnvironment')}
      </p>

      <fieldset>
        <legend>{t('admin.mail.sender')}</legend>
        <label>
          {t('admin.mail.fromAddress')}
          <input type="email" required maxLength={255} autoComplete="off" {...field('fromAddress')} />
          {fieldError('fromAddress')}
          <span className="hint">{t('admin.mail.fromAddressHint')}</span>
        </label>
        <label>
          {t('admin.mail.fromName')}
          <input maxLength={100} {...field('fromName')} />
          {fieldError('fromName')}
        </label>
      </fieldset>

      <fieldset>
        <legend>{t('admin.mail.server')}</legend>
        <div className="grid-2">
          <label>
            {t('admin.mail.host')}
            <input required maxLength={255} autoComplete="off" spellCheck={false} placeholder="smtp.example.com" {...field('host')} />
            {fieldError('host')}
          </label>
          <label>
            {t('admin.mail.port')}
            <input type="number" required min={1} max={65535} {...field('port')} />
            {fieldError('port')}
          </label>
        </div>
        <label>
          {t('admin.mail.security')}
          <select value={form.security} onChange={(e) => changeSecurity(e.target.value as MailSecurity)}>
            {SECURITY.map((s) => <option key={s} value={s}>{t(`admin.mail.securityOption.${s}`)}</option>)}
          </select>
        </label>
        <div className="grid-2">
          <label>
            {t('admin.mail.username')}
            <input maxLength={255} autoComplete="off" spellCheck={false} {...field('username')} />
            {fieldError('username')}
          </label>
          <label>
            {t('admin.mail.password')}
            <input
              type="password"
              maxLength={500}
              autoComplete="new-password"
              disabled={!form.username.trim()}
              placeholder={keepsPassword ? '••••••••' : ''}
              {...field('password')}
            />
            <span className="hint">{form.username.trim() ? (keepsPassword ? t('admin.mail.passwordKeep') : t('admin.mail.passwordNew')) : t('admin.mail.noLogin')}</span>
          </label>
        </div>
      </fieldset>

      <div className="actions">
        <button type="submit" disabled={busy}>{t('host.save')}</button>
      </div>

      <fieldset>
        <legend>{t('admin.mail.test')}</legend>
        <label>
          {t('admin.mail.testTo')}
          <input type="email" maxLength={255} value={testTo} onChange={(e) => setTestTo(e.target.value)} aria-invalid={fields.to ? true : undefined} />
          {fieldError('to')}
          <span className="hint">{t('admin.mail.testHint')}</span>
        </label>
        <div className="actions">
          <button type="button" className="secondary" disabled={busy || !testTo.trim()} onClick={sendTest}>{t('admin.mail.sendTest')}</button>
        </div>
      </fieldset>

      {status && <p className={status.ok ? 'success' : 'error'} role={status.ok ? 'status' : 'alert'}>{status.text}</p>}
    </form>
  )
}
