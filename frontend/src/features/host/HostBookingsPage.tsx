import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { apiGet } from '../../shared/api/client'
import type { BookingStatus } from '../booking/types'
import type { Property } from '../listing/types'
import { HostBookingCard } from './HostBookingCard'
import { LogBookingForm } from './LogBookingForm'
import { useHostBookings } from './useHostBookings'

const CURRENT: BookingStatus[] = ['CONFIRMED', 'CHECKED_IN']

export function HostBookingsPage() {
  const { t } = useTranslation()
  const { bookings, error, add, cardProps } = useHostBookings()
  const [listings, setListings] = useState<Property[]>([])
  const [logging, setLogging] = useState(false)

  useEffect(() => {
    // Only for writing down a booking; without them that button stays away
    apiGet<Property[]>('/api/v1/host/properties')
      .then((all) => setListings(all.filter((p) => p.status === 'APPROVED')))
      .catch(() => {})
  }, [])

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
            add(b)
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
              {groups[group].map((b) => <HostBookingCard key={b.id} {...cardProps(b)} />)}
            </ul>
          </section>
        )
      ))}
    </section>
  )
}
