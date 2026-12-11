import { useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { DateInput } from '../../shared/DateInput'
import { addDays, todayInLuanda } from '../calendar/dates'

/** Moves the last free day of an owner's trial. */
export function TrialForm({ endsOn, busy, onSave }: { endsOn: string; busy: boolean; onSave: (endsOn: string) => void }) {
  const { t } = useTranslation()
  const [open, setOpen] = useState(false)
  const [day, setDay] = useState(endsOn)
  if (!open) return <button type="button" className="secondary" onClick={() => setOpen(true)}>{t('admin.changeTrial')}</button>

  const today = todayInLuanda()
  const submit = (event: FormEvent) => {
    event.preventDefault()
    onSave(day)
    setOpen(false)
  }
  return (
    <form className="form reason-form" onSubmit={submit}>
      <label>
        {t('admin.trialEnd')}
        <DateInput min={today} max={addDays(today, 730)} value={day} onChange={(e) => setDay(e.target.value)} required />
        <span className="hint">{t('admin.trialHint')}</span>
      </label>
      <div className="actions">
        <button type="submit" disabled={busy}>{t('host.save')}</button>
        <button type="button" className="secondary" onClick={() => setOpen(false)}>{t('booking.back')}</button>
      </div>
    </form>
  )
}
