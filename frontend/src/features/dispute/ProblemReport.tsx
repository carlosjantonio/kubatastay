import { useEffect, useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { apiGet, apiPost } from '../../shared/api/client'
import { useErrorMessage } from '../auth/useErrorMessage'
import { formatMoment } from '../calendar/dates'
import { DISPUTE_CATEGORIES, type StayProblem } from './types'

/** Lets a guest report a problem on the first two days of a stay, and shows what came of it. */
export function ProblemReport({ bookingId }: { bookingId: string }) {
  const { t, i18n } = useTranslation()
  const errorMessage = useErrorMessage()
  const [problem, setProblem] = useState<StayProblem | null>(null)
  const [open, setOpen] = useState(false)
  const [category, setCategory] = useState('')
  const [description, setDescription] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const path = `/api/v1/bookings/${bookingId}/dispute`

  useEffect(() => {
    apiGet<StayProblem>(path).then(setProblem).catch((e) => setError(errorMessage(e)))
  }, [path, errorMessage])

  async function submit(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    setError(null)
    try {
      setProblem(await apiPost<StayProblem>(path, { category, description }))
    } catch (e) {
      setError(errorMessage(e))
    } finally {
      setBusy(false)
    }
  }

  const report = problem?.report
  return (
    <>
      {error && <p className="error" role="alert">{error}</p>}
      {report && (
        <div className="notice">
          <strong>{t('dispute.reported')}: {t(`dispute.categories.${report.category}`)}</strong>{' '}
          <span className="hint">{formatMoment(report.openedAt, i18n.language)}</span>
          <p className="pre">{report.description}</p>
          {report.resolution
            ? <div className="reply"><strong>{t('dispute.outcome')}</strong><p className="pre">{report.resolution}</p></div>
            : <p>{t('dispute.waiting')}</p>}
        </div>
      )}
      {problem?.canReport && !open && (
        <p><button type="button" className="link danger" onClick={() => setOpen(true)}>{t('dispute.report')}</button></p>
      )}
      {problem?.canReport && open && (
        <form className="form log-booking" onSubmit={(e) => void submit(e)}>
          <h2>{t('dispute.report')}</h2>
          <p className="hint">{t('dispute.hint')}</p>
          <label>
            {t('dispute.what')}
            <select value={category} onChange={(e) => setCategory(e.target.value)} required>
              <option value="" disabled>{t('dispute.choose')}</option>
              {DISPUTE_CATEGORIES.map((c) => <option key={c} value={c}>{t(`dispute.categories.${c}`)}</option>)}
            </select>
          </label>
          <label>
            {t('dispute.describe')}
            <textarea rows={4} maxLength={2000} value={description} onChange={(e) => setDescription(e.target.value)} required />
          </label>
          <div className="actions">
            <button type="submit" disabled={busy}>{t('dispute.send')}</button>
            <button type="button" className="secondary" onClick={() => setOpen(false)}>{t('booking.back')}</button>
          </div>
        </form>
      )}
    </>
  )
}
