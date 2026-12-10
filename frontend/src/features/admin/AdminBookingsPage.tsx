import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { BookingBadge } from '../booking/BookingBadge'
import { BOOKING_STATUSES } from '../booking/types'
import { formatDay } from '../calendar/dates'
import { formatKz } from '../calendar/money'
import { AdminSearch } from './AdminSearch'
import { Contact } from './Contact'
import { Pager } from './Pager'
import type { AdminBooking, Page } from './types'
import { useAdminData } from './useAdminData'

/** Every booking on the platform. Only to look at: the guest and the owner take the steps. */
export function AdminBookingsPage() {
  const { t, i18n } = useTranslation()
  const [filter, setFilter] = useState({ q: '', status: '', page: 0 })
  const query = new URLSearchParams({ q: filter.q, page: String(filter.page) })
  if (filter.status) query.set('status', filter.status)
  const { data, error } = useAdminData<Page<AdminBooking>>(`/api/v1/admin/bookings?${query}`)

  return (
    <>
      <AdminSearch label={t('admin.searchBookings')} onSearch={(q) => setFilter((f) => ({ ...f, q, page: 0 }))}>
        <label>
          {t('admin.status')}
          <select value={filter.status} onChange={(e) => setFilter((f) => ({ ...f, status: e.target.value, page: 0 }))}>
            <option value="">{t('admin.all')}</option>
            {BOOKING_STATUSES.map((s) => <option key={s} value={s}>{t(`booking.status.${s}`)}</option>)}
          </select>
        </label>
      </AdminSearch>
      {error && <p className="error" role="alert">{error}</p>}
      {data && <p className="muted">{t('admin.bookingCount', { count: data.total })}</p>}
      <ul className="cards">
        {data?.items.map((b) => (
          <li key={b.id} className="card booking">
            <div className="row-between">
              <strong>{b.propertyTitle} · {b.city}</strong>
              <span>
                {b.disputed && <span className="badge badge-rejected">{t('admin.disputed')}</span>}{' '}
                <BookingBadge status={b.status} />
              </span>
            </div>
            <p>
              {formatDay(b.checkIn, i18n.language)} – {formatDay(b.checkOut, i18n.language)} · {t('booking.guests', { count: b.guests })} · {formatKz(b.total)}
              {b.source !== 'APP' && <> · {t(`booking.sources.${b.source}`)}</>}
            </p>
            <Contact label={t('admin.guest')} name={b.guestName} phone={b.guestPhone} email={b.guestEmail} />
            <Contact label={t('booking.host')} name={b.hostName} phone={b.hostPhone} email={b.hostEmail} />
            {b.cancelledBy && <p>{t(`admin.cancelledBy.${b.cancelledBy}`)}</p>}
            {b.reason && <p>{t('booking.reason')}: {b.reason}</p>}
          </li>
        ))}
      </ul>
      {data && <Pager page={data} onChange={(page) => setFilter((f) => ({ ...f, page }))} />}
    </>
  )
}
