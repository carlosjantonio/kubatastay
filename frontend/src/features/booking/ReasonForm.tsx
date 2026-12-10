import { useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'

interface Props {
  /** What the button that opens the form, and the one that sends it, say. */
  action: string
  hint: string
  /** Instead of "Reason". */
  label?: string
  required?: boolean
  maxLength?: number
  busy: boolean
  onSubmit: (reason: string) => void
}

/** A step that can't be taken back: asks once more, with room for an explanation. */
export function ReasonForm({ action, hint, label, required, maxLength = 500, busy, onSubmit }: Props) {
  const { t } = useTranslation()
  const [open, setOpen] = useState(false)
  const [reason, setReason] = useState('')

  if (!open) return <button type="button" className="secondary" disabled={busy} onClick={() => setOpen(true)}>{action}</button>

  const submit = (event: FormEvent) => {
    event.preventDefault()
    onSubmit(reason)
  }
  return (
    <form className="form reason-form" onSubmit={submit}>
      <label>
        {label ?? t('booking.reason')}
        <textarea rows={2} maxLength={maxLength} required={required} value={reason} onChange={(e) => setReason(e.target.value)} autoFocus />
        <span className="hint">{hint}</span>
      </label>
      <div className="actions">
        <button type="submit" disabled={busy}>{action}</button>
        <button type="button" className="secondary" onClick={() => setOpen(false)}>{t('booking.back')}</button>
      </div>
    </form>
  )
}
