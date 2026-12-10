import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { apiGet } from '../../shared/api/client'
import { useErrorMessage } from '../auth/useErrorMessage'
import type { StayReviews } from '../review/types'
import { BookingBadge } from './BookingBadge'
import { StaySummary } from './StaySummary'
import type { Booking } from './types'

export function MyBookingsPage() {
  const { t } = useTranslation()
  const errorMessage = useErrorMessage()
  const [bookings, setBookings] = useState<Booking[] | null>(null)
  const [toReview, setToReview] = useState<string[]>([])
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    apiGet<Booking[]>('/api/v1/bookings').then(setBookings).catch((e) => setError(errorMessage(e)))
    // Only a reminder; the bookings are shown without it
    apiGet<StayReviews[]>('/api/v1/reviews')
      .then((all) => setToReview(all.filter((r) => r.canReview).map((r) => r.bookingId)))
      .catch(() => {})
  }, [errorMessage])

  return (
    <section>
      <h1>{t('booking.mine')}</h1>
      {error && <p className="error" role="alert">{error}</p>}
      {bookings?.length === 0 && <p>{t('booking.none')} <Link to="/">{t('nav.search')}</Link></p>}
      <ul className="cards">
        {bookings?.map((b) => (
          <li key={b.id} className="card booking">
            <div className="row-between">
              <Link to={`/bookings/${b.id}`}><strong>{b.property.title}</strong></Link>
              <BookingBadge status={b.status} />
            </div>
            <StaySummary booking={b} />
            {toReview.includes(b.id) && <p><Link to={`/bookings/${b.id}`}>{t('review.ask.GUEST', { about: b.property.title })}</Link></p>}
          </li>
        ))}
      </ul>
    </section>
  )
}
