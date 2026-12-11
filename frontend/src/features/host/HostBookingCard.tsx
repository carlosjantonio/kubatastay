import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { apiPost } from '../../shared/api/client'
import { useErrorMessage } from '../auth/useErrorMessage'
import { BookingBadge } from '../booking/BookingBadge'
import { ReasonForm } from '../booking/ReasonForm'
import { StaySummary } from '../booking/StaySummary'
import type { Booking } from '../booking/types'
import { formatMoment, todayInLuanda } from '../calendar/dates'
import { MessageButton } from '../messaging/MessageButton'
import { ReviewList } from '../review/ReviewList'
import { AverageRating } from '../review/Stars'
import { StayReview } from '../review/StayReview'
import type { HostReviews, StayReviews } from '../review/types'

interface Props {
  booking: Booking
  guestRating?: HostReviews['guests'][number]
  reviews?: StayReviews
  onChange: (booking: Booking) => void
  onReviews: (reviews: StayReviews) => void
}

/** One booking of an owner's listing, with the steps that are possible now. */
export function HostBookingCard({ booking, guestRating, reviews, onChange, onReviews }: Props) {
  const { t, i18n } = useTranslation()
  const errorMessage = useErrorMessage()
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  async function act(step: string, body?: { reason: string }) {
    setBusy(true)
    setError(null)
    try {
      onChange(await apiPost<Booking>(`/api/v1/host/bookings/${booking.id}/${step}`, body))
    } catch (e) {
      setError(errorMessage(e))
    } finally {
      setBusy(false)
    }
  }

  const started = booking.checkIn <= todayInLuanda()
  return (
    <li className="card booking">
      <div className="row-between">
        <h3>{booking.guestName}</h3>
        <BookingBadge status={booking.status} />
      </div>
      <p className="muted">
        {booking.property.title}
        {booking.source !== 'APP' && <> · {t(`booking.sources.${booking.source}`)}</>}
      </p>
      {guestRating && (
        <details>
          <summary>{t('review.guestRating')} <AverageRating {...guestRating} /></summary>
          <ReviewList path={`/api/v1/host/bookings/${booking.id}/guest-reviews`} />
        </details>
      )}
      <StaySummary booking={booking} />
      {booking.message && <p className="pre">“{booking.message}”</p>}
      {booking.reason && <p>{t('booking.reason')}: {booking.reason}</p>}
      {booking.status === 'REQUESTED' && booking.expiresAt && (
        <p className="hint">{t('booking.answerBy', { until: formatMoment(booking.expiresAt, i18n.language) })}</p>
      )}
      {error && <p className="error" role="alert">{error}</p>}
      {booking.status === 'REQUESTED' && (
        <div className="actions">
          <button type="button" disabled={busy} className="accent" onClick={() => void act('confirm')}>{t('booking.confirm')}</button>
          <ReasonForm action={t('booking.decline')} hint={t('booking.reasonForGuest')} busy={busy} onSubmit={(reason) => void act('decline', { reason })} />
        </div>
      )}
      {booking.status === 'CONFIRMED' && (
        <div className="actions">
          {started && (
            <>
              <button type="button" disabled={busy} onClick={() => void act('check-in')}>{t('booking.checkInGuest')}</button>
              <button type="button" className="secondary" disabled={busy} onClick={() => void act('no-show')}>{t('booking.markNoShow')}</button>
            </>
          )}
          <ReasonForm action={t('booking.cancel')} hint={t('booking.reasonForGuest')} busy={busy} onSubmit={(reason) => void act('cancel', { reason })} />
        </div>
      )}
      {booking.status === 'CHECKED_IN' && (
        <div className="actions">
          <button type="button" disabled={busy} onClick={() => void act('complete')}>{t('booking.complete')}</button>
        </div>
      )}
      {(booking.guestPhone || booking.source === 'APP') && (
        <div className="contact">
          {booking.guestPhone && <a href={`tel:${booking.guestPhone}`}>{booking.guestPhone}</a>}
          {booking.source === 'APP' && <MessageButton about={{ bookingId: booking.id }} label={t('messages.toGuest')} />}
        </div>
      )}
      {reviews && <StayReview stay={reviews} side="HOST" about={booking.guestName} onChange={onReviews} />}
    </li>
  )
}
