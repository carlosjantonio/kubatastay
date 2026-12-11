import { useTranslation } from 'react-i18next'
import { daysBetween, formatDay } from '../calendar/dates'
import { formatKz } from '../calendar/money'
import type { Booking } from './types'

/** Dates, room and guests, with the total beside them. */
export function StaySummary({ booking }: { booking: Booking }) {
  const { t, i18n } = useTranslation()
  const parts = [
    booking.roomName && `${booking.rooms} × ${booking.roomName}`,
    t('booking.guests', { count: booking.guests }),
  ].filter(Boolean)
  return (
    <div className="stay-summary">
      <div>
        <p>
          <strong>
            {formatDay(booking.checkIn, i18n.language)} – {formatDay(booking.checkOut, i18n.language)}{' '}
            ({t('stay.nights', { count: daysBetween(booking.checkIn, booking.checkOut) })})
          </strong>
        </p>
        <p>{parts.join(' · ')}</p>
      </div>
      <p className="amount">{formatKz(booking.total)}</p>
    </div>
  )
}
