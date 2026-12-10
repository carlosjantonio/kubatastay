import { useCallback, useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { apiGet, apiPost } from '../../shared/api/client'
import { useErrorMessage } from '../auth/useErrorMessage'
import { BookingBadge } from '../booking/BookingBadge'
import { ReasonForm } from '../booking/ReasonForm'
import { StaySummary } from '../booking/StaySummary'
import type { Booking, BookingStatus } from '../booking/types'
import { formatMoment, todayInLuanda } from '../calendar/dates'
import { MessageButton } from '../messaging/MessageButton'
import { ReviewList } from '../review/ReviewList'
import { AverageRating } from '../review/Stars'
import { StayReview } from '../review/StayReview'
import type { HostReviews, StayReviews } from '../review/types'
import type { Property } from '../listing/types'
import { LogBookingForm } from './LogBookingForm'

const CURRENT: BookingStatus[] = ['CONFIRMED', 'CHECKED_IN']

export function HostBookingsPage() {
  const { t } = useTranslation()
  const errorMessage = useErrorMessage()
  const [bookings, setBookings] = useState<Booking[] | null>(null)
  const [listings, setListings] = useState<Property[]>([])
  const [reviews, setReviews] = useState<HostReviews | null>(null)
  const [logging, setLogging] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const loadReviews = useCallback(() => {
    apiGet<HostReviews>('/api/v1/host/reviews').then(setReviews).catch((e) => setError(errorMessage(e)))
  }, [errorMessage])

  useEffect(() => {
    loadReviews()
    apiGet<Booking[]>('/api/v1/host/bookings').then(setBookings).catch((e) => setError(errorMessage(e)))
    apiGet<Property[]>('/api/v1/host/properties')
      .then((all) => setListings(all.filter((p) => p.status === 'APPROVED')))
      .catch((e) => setError(errorMessage(e)))
  }, [errorMessage, loadReviews])

  const replace = (changed: Booking) => {
    setBookings((all) => all?.map((b) => (b.id === changed.id ? changed : b)) ?? null)
    if (changed.status === 'COMPLETED') loadReviews()
  }
  const replaceReviews = (changed: StayReviews) =>
    setReviews((all) => all && { ...all, bookings: all.bookings.map((r) => (r.bookingId === changed.bookingId ? changed : r)) })

  const groups = bookings && {
    requests: bookings.filter((b) => b.status === 'REQUESTED'),
    current: bookings.filter((b) => CURRENT.includes(b.status)),
    past: bookings.filter((b) => b.status !== 'REQUESTED' && !CURRENT.includes(b.status)).reverse(),
  }

  return (
    <section>
      <div className="row-between">
        <h1>{t('booking.received')}</h1>
        {listings.length > 0 && !logging && (
          <button type="button" className="button" onClick={() => setLogging(true)}>{t('booking.log.open')}</button>
        )}
      </div>
      {error && <p className="error" role="alert">{error}</p>}
      {logging && (
        <LogBookingForm
          listings={listings}
          onClose={() => setLogging(false)}
          onLogged={(b) => {
            setBookings((all) => [...(all ?? []), b].sort((x, y) => x.checkIn.localeCompare(y.checkIn)))
            setLogging(false)
          }}
        />
      )}
      {groups && (['requests', 'current', 'past'] as const).map((group) => (
        (group !== 'past' || groups.past.length > 0) && (
          <section key={group}>
            <h2>{t(`booking.groups.${group}`)}</h2>
            {groups[group].length === 0 && <p className="muted">{t(`booking.empty.${group}`)}</p>}
            <ul className="cards">
              {groups[group].map((b) => (
                <HostBooking
                  key={b.id}
                  booking={b}
                  guestRating={reviews?.guests.find((g) => g.bookingId === b.id)}
                  reviews={reviews?.bookings.find((r) => r.bookingId === b.id)}
                  onChange={replace}
                  onReviews={replaceReviews}
                />
              ))}
            </ul>
          </section>
        )
      ))}
    </section>
  )
}

interface HostBookingProps {
  booking: Booking
  guestRating?: HostReviews['guests'][number]
  reviews?: StayReviews
  onChange: (booking: Booking) => void
  onReviews: (reviews: StayReviews) => void
}

function HostBooking({ booking, guestRating, reviews, onChange, onReviews }: HostBookingProps) {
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
        <strong>{booking.guestName}</strong>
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
      {booking.guestPhone && <p><a href={`tel:${booking.guestPhone}`}>{booking.guestPhone}</a></p>}
      {booking.source === 'APP' && <div className="actions"><MessageButton about={{ bookingId: booking.id }} label={t('messages.toGuest')} /></div>}
      {booking.message && <p className="pre">“{booking.message}”</p>}
      {booking.reason && <p>{t('booking.reason')}: {booking.reason}</p>}
      {booking.status === 'REQUESTED' && booking.expiresAt && (
        <p className="hint">{t('booking.answerBy', { until: formatMoment(booking.expiresAt, i18n.language) })}</p>
      )}
      {error && <p className="error" role="alert">{error}</p>}
      {booking.status === 'REQUESTED' && (
        <div className="actions">
          <button type="button" disabled={busy} onClick={() => void act('confirm')}>{t('booking.confirm')}</button>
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
      {reviews && <StayReview stay={reviews} side="HOST" about={booking.guestName} onChange={onReviews} />}
    </li>
  )
}
