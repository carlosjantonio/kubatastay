import { useCallback, useEffect, useState } from 'react'
import { apiGet } from '../../shared/api/client'
import { useErrorMessage } from '../auth/useErrorMessage'
import type { Booking } from '../booking/types'
import type { HostReviews, StayReviews } from '../review/types'

/** The owner's bookings, first arrival first, with their reviews; kept up to date as they change on the page. */
export function useHostBookings() {
  const errorMessage = useErrorMessage()
  const [bookings, setBookings] = useState<Booking[] | null>(null)
  const [reviews, setReviews] = useState<HostReviews | null>(null)
  const [error, setError] = useState<string | null>(null)

  const loadReviews = useCallback(() => {
    apiGet<HostReviews>('/api/v1/host/reviews').then(setReviews).catch((e) => setError(errorMessage(e)))
  }, [errorMessage])

  useEffect(() => {
    loadReviews()
    apiGet<Booking[]>('/api/v1/host/bookings').then(setBookings).catch((e) => setError(errorMessage(e)))
  }, [errorMessage, loadReviews])

  const add = (booking: Booking) =>
    setBookings((all) => [...(all ?? []), booking].sort((x, y) => x.checkIn.localeCompare(y.checkIn)))

  /** What a booking's card needs. */
  const cardProps = (booking: Booking) => ({
    booking,
    guestRating: reviews?.guests.find((g) => g.bookingId === booking.id),
    reviews: reviews?.bookings.find((r) => r.bookingId === booking.id),
    onChange: (changed: Booking) => {
      setBookings((all) => all?.map((b) => (b.id === changed.id ? changed : b)) ?? null)
      if (changed.status === 'COMPLETED') loadReviews()
    },
    onReviews: (changed: StayReviews) =>
      setReviews((all) => all && { ...all, bookings: all.bookings.map((r) => (r.bookingId === changed.bookingId ? changed : r)) }),
  })

  return { bookings, reviews, error, add, cardProps }
}
