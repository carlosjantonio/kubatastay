import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useParams } from 'react-router'
import { apiGet, apiPost } from '../../shared/api/client'
import { useErrorMessage } from '../auth/useErrorMessage'
import { formatMoment } from '../calendar/dates'
import { ProblemReport } from '../dispute/ProblemReport'
import { MessageButton } from '../messaging/MessageButton'
import { StayReview } from '../review/StayReview'
import type { StayReviews } from '../review/types'
import { BookingBadge } from './BookingBadge'
import { ReasonForm } from './ReasonForm'
import { StaySummary } from './StaySummary'
import type { Booking } from './types'

/** One booking and its status, for the guest. */
export function BookingPage() {
  const { bookingId } = useParams()
  const { t, i18n } = useTranslation()
  const errorMessage = useErrorMessage()
  const [booking, setBooking] = useState<Booking | null>(null)
  const [reviews, setReviews] = useState<StayReviews | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    apiGet<Booking>(`/api/v1/bookings/${bookingId}`).then(setBooking).catch((e) => setError(errorMessage(e)))
  }, [bookingId, errorMessage])

  const completed = booking?.status === 'COMPLETED'
  useEffect(() => {
    if (!completed) return
    apiGet<StayReviews[]>('/api/v1/reviews')
      .then((all) => setReviews(all.find((r) => r.bookingId === bookingId) ?? null))
      .catch((e) => setError(errorMessage(e)))
  }, [completed, bookingId, errorMessage])

  async function cancel(reason: string) {
    setBusy(true)
    setError(null)
    try {
      setBooking(await apiPost<Booking>(`/api/v1/bookings/${bookingId}/cancel`, { reason }))
    } catch (e) {
      setError(errorMessage(e))
    } finally {
      setBusy(false)
    }
  }

  const place = booking?.property
  return (
    <section className="booking-page">
      <p><Link to="/bookings">← {t('booking.mine')}</Link></p>
      {error && <p className="error" role="alert">{error}</p>}
      {booking && place && (
        <>
          <div className="row-between">
            <h1><Link to={`/listings/${place.id}`}>{place.title}</Link></h1>
            <BookingBadge status={booking.status} />
          </div>
          <p className="notice">
            {booking.status === 'CANCELLED'
              ? t(`booking.cancelledBy.${booking.cancelledBy}`)
              : t(`booking.explain.${booking.status}`, {
                  until: booking.expiresAt && formatMoment(booking.expiresAt, i18n.language),
                })}
          </p>
          {booking.reason && <p>{t('booking.reason')}: {booking.reason}</p>}
          <StaySummary booking={booking} />
          <ProblemReport bookingId={booking.id} />
          {reviews && <StayReview stay={reviews} side="GUEST" about={place.title} onChange={setReviews} />}
          <p className="muted">{[place.neighbourhood, place.city, place.province].filter(Boolean).join(', ')}</p>
          {place.address && (
            <>
              <h2>{t('booking.arrival')}</h2>
              <p>{t('booking.address')}: <strong>{place.address}</strong></p>
              {place.checkInFrom && <p>{t('listing.checkIn', { time: place.checkInFrom.slice(0, 5) })}</p>}
              <p>{t('booking.host')}: {booking.hostName}{booking.hostPhone && <>, <a href={`tel:${booking.hostPhone}`}>{booking.hostPhone}</a></>}</p>
              <p>{t('listing.payOnArrival')}</p>
            </>
          )}
          {booking.message && <p className="pre">{t('booking.yourMessage')}: {booking.message}</p>}
          <p className="muted">{t(`listing.policies.${booking.cancellationPolicy}`)}</p>
          <div className="actions">
            <MessageButton about={{ bookingId: booking.id }} label={t('messages.toOwner')} />
            {(booking.status === 'REQUESTED' || booking.status === 'CONFIRMED') && (
              <ReasonForm
                action={t(booking.status === 'REQUESTED' ? 'booking.withdraw' : 'booking.cancel')}
                hint={t('booking.reasonForHost')}
                busy={busy}
                onSubmit={(reason) => void cancel(reason)}
              />
            )}
          </div>
        </>
      )}
    </section>
  )
}
