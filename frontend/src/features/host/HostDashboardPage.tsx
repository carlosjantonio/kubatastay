import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { apiGet } from '../../shared/api/client'
import { useErrorMessage } from '../auth/useErrorMessage'
import { addDays, todayInLuanda } from '../calendar/dates'
import type { BookingStatus } from '../booking/types'
import type { Property } from '../listing/types'
import { VerificationNotice } from '../verification/VerificationNotice'
import { HostBookingCard } from './HostBookingCard'
import { HostListings } from './HostListings'
import { TrialStatus, type Subscription } from './TrialStatus'
import { useHostBookings } from './useHostBookings'

const NOT_COUNTED: BookingStatus[] = ['REQUESTED', 'DECLINED', 'EXPIRED', 'CANCELLED']

/** What an owner has to do now, then how things stand. Every booking is on its own page. */
export function HostDashboardPage() {
  const { t } = useTranslation()
  const errorMessage = useErrorMessage()
  const { bookings, reviews, error, cardProps } = useHostBookings()
  const [listings, setListings] = useState<Property[] | null>(null)
  const [subscription, setSubscription] = useState<Subscription | null>(null)
  const [ownError, setOwnError] = useState<string | null>(null)

  useEffect(() => {
    apiGet<Property[]>('/api/v1/host/properties').then(setListings).catch((e) => setOwnError(errorMessage(e)))
  }, [errorMessage])

  // Asked again when a booking is confirmed or cancelled, because the month's numbers change with it
  const counted = bookings?.filter((b) => !NOT_COUNTED.includes(b.status)).length
  useEffect(() => {
    if (counted === undefined) return
    apiGet<Subscription>('/api/v1/host/subscription').then(setSubscription).catch((e) => setOwnError(errorMessage(e)))
  }, [counted, errorMessage])

  const today = todayInLuanda()
  const nextWeek = addDays(today, 7)
  const confirmed = bookings?.filter((b) => b.status === 'CONFIRMED') ?? []
  const staying = bookings?.filter((b) => b.status === 'CHECKED_IN') ?? []
  const groups = {
    // The one that lapses first on top
    requests: (bookings ?? []).filter((b) => b.status === 'REQUESTED').sort((a, b) => a.expiresAt!.localeCompare(b.expiresAt!)),
    // Late ones too, until the owner says what happened
    arrivals: confirmed.filter((b) => b.checkIn <= today),
    departures: staying.filter((b) => b.checkOut <= today),
    soon: confirmed.filter((b) => b.checkIn > today && b.checkIn <= nextWeek),
  }
  const toReview = reviews?.bookings.filter((r) => r.canReview).length ?? 0

  return (
    <section>
      <div className="row-between">
        <h1>{t('nav.dashboard')}</h1>
        <Link to="/host/bookings">{t('dashboard.all')}</Link>
      </div>
      {(error ?? ownError) && <p className="error" role="alert">{error ?? ownError}</p>}
      <VerificationNotice />
      {bookings && (
        <>
          <dl className="tiles">
            <div className={groups.requests.length > 0 ? 'urgent' : undefined}><dt>{t('dashboard.requests')}</dt><dd>{groups.requests.length}</dd></div>
            <div><dt>{t('dashboard.arrivals')}</dt><dd>{groups.arrivals.length}</dd></div>
            <div><dt>{t('dashboard.staying')}</dt><dd>{staying.length}</dd></div>
            <div><dt>{t('dashboard.soon')}</dt><dd>{groups.soon.length}</dd></div>
          </dl>
          {toReview > 0 && <p className="notice"><Link to="/host/bookings">{t('dashboard.toReview', { count: toReview })}</Link></p>}
        </>
      )}
      <div className="dashboard">
        <div>
          {bookings && (['requests', 'arrivals', 'departures', 'soon'] as const).map((group) => (
            (group === 'requests' || groups[group].length > 0) && (
              <section key={group}>
                <h2>{t(`dashboard.${group}`)}</h2>
                {groups[group].length === 0 && <p className="muted">{t('booking.empty.requests')}</p>}
                <ul className="cards">{groups[group].map((b) => <HostBookingCard key={b.id} {...cardProps(b)} />)}</ul>
              </section>
            )
          ))}
        </div>
        <aside>
          {subscription && <TrialStatus subscription={subscription} />}
          {listings && <HostListings listings={listings} />}
        </aside>
      </div>
    </section>
  )
}
