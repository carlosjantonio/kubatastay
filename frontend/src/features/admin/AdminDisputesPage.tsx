import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { apiPost } from '../../shared/api/client'
import { BookingBadge } from '../booking/BookingBadge'
import { ReasonForm } from '../booking/ReasonForm'
import { formatDay, formatMoment } from '../calendar/dates'
import { formatKz } from '../calendar/money'
import { StatusBadge } from '../listing/StatusBadge'
import { Contact } from './Contact'
import { PauseControl } from './PauseControl'
import type { Dispute } from './types'
import { useAdminData } from './useAdminData'

export function AdminDisputesPage() {
  const { t, i18n } = useTranslation()
  const [open, setOpen] = useState(true)
  const { data, error, busy, act } = useAdminData<Dispute[]>(`/api/v1/admin/disputes?open=${open}`)
  return (
    <>
      <div className="view-switch filters">
        <button type="button" aria-pressed={open} onClick={() => setOpen(true)}>{t('admin.open')}</button>
        <button type="button" aria-pressed={!open} onClick={() => setOpen(false)}>{t('admin.settled')}</button>
      </div>
      {error && <p className="error" role="alert">{error}</p>}
      {data?.length === 0 && <p>{t('admin.noDisputes')}</p>}
      <ul className="cards">
        {data?.map((d) => (
          <li key={d.id} className="card booking">
            <div className="row-between">
              <h2>{t(`dispute.categories.${d.category}`)}</h2>
              <span className="hint">{formatMoment(d.openedAt, i18n.language)}</span>
            </div>
            <p className="pre">“{d.description}”</p>
            <p><strong>{d.propertyTitle}</strong> <StatusBadge status={d.propertyStatus} /></p>
            <p>
              {formatDay(d.checkIn, i18n.language)} – {formatDay(d.checkOut, i18n.language)} · {formatKz(d.total)}{' '}
              <BookingBadge status={d.bookingStatus} />
            </p>
            <Contact label={t('admin.guest')} name={d.guestName} phone={d.guestPhone} email={d.guestEmail} />
            <Contact label={t('booking.host')} name={d.hostName} phone={d.hostPhone} email={d.hostEmail} />
            {d.resolution && <div className="reply"><strong>{t('dispute.outcome')}</strong><p className="pre">{d.resolution}</p></div>}
            <div className="actions">
              {open && (
                <ReasonForm
                  action={t('admin.settle')}
                  label={t('dispute.outcome')}
                  hint={t('admin.settleHint')}
                  required
                  maxLength={2000}
                  busy={busy}
                  onSubmit={(resolution) => void act(() => apiPost(`/api/v1/admin/disputes/${d.id}/resolve`, { resolution }))}
                />
              )}
              <PauseControl propertyId={d.propertyId} status={d.propertyStatus} busy={busy} act={act} />
            </div>
          </li>
        ))}
      </ul>
    </>
  )
}
