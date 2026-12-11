import { useEffect, useState, type ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { useSearchParams } from 'react-router'
import { apiGet } from '../../shared/api/client'
import { useErrorMessage } from '../auth/useErrorMessage'
import { addDays, addMonths, formatDay, isDay, todayInLuanda } from '../calendar/dates'
import { MonthGrid } from '../calendar/MonthGrid'
import { CellPrice } from '../calendar/CellPrice'
import { formatKz } from '../calendar/money'
import type { PublicCalendar, Quote } from '../calendar/types'
import { RequestToBook } from '../booking/RequestToBook'
import { MessageButton } from '../messaging/MessageButton'
import type { PublicProperty } from './types'
import { WhatsAppLink } from './WhatsAppLink'

/** The field keeps what is typed, even when empty; the quote uses a whole number in range. */
const clamp = (text: string, max: number) => Math.min(max, Math.max(1, Math.trunc(Number(text)) || 1))

interface Props {
  listing: PublicProperty
  /** What stands above the calendar, and below it. On wide screens the price card is next to all of it. */
  intro: ReactNode
  children: ReactNode
}

/** Shows free nights and what a stay costs, and lets the guest ask for it. */
export function StayPicker({ listing, intro, children }: Props) {
  const { t, i18n } = useTranslation()
  const errorMessage = useErrorMessage()
  const base = `/api/v1/public/properties/${listing.id}`
  const isHome = listing.type === 'HOME'
  // Search links here with the dates, guests and room it found.
  const [params] = useSearchParams()
  const [found] = useState(() => {
    const [from, to] = [params.get('checkIn'), params.get('checkOut')]
    const valid = isDay(from) && isDay(to) && from >= todayInLuanda() && to > from
    return { checkIn: valid ? from : null, checkOut: valid ? to : null }
  })
  const [month, setMonth] = useState(() => addMonths(found.checkIn ?? todayInLuanda(), 0))
  const [calendar, setCalendar] = useState<PublicCalendar | null>(null)
  const [roomTypeId, setRoomTypeId] = useState(
    () => (listing.roomTypes.find((r) => r.id === params.get('roomTypeId')) ?? listing.roomTypes[0])?.id ?? null,
  )
  const [checkIn, setCheckIn] = useState(found.checkIn)
  const [checkOut, setCheckOut] = useState(found.checkOut)
  const [guests, setGuests] = useState(params.get('guests') ?? '1')
  const [rooms, setRooms] = useState(params.get('rooms') ?? '1')
  const [quote, setQuote] = useState<Quote | null>(null)
  const [error, setError] = useState<string | null>(null)
  /** Counts up to ask for prices again after they changed. */
  const [refresh, setRefresh] = useState(0)

  useEffect(() => {
    let current = true
    apiGet<PublicCalendar>(`${base}/calendar?from=${month}&to=${addDays(addMonths(month, 1), -1)}`)
      .then((c) => current && setCalendar(c))
      .catch((e) => current && setError(errorMessage(e)))
    return () => { current = false }
  }, [base, month, refresh, errorMessage])

  const guestCount = clamp(guests, 1000)
  const roomCount = isHome ? 1 : clamp(rooms, 100)

  useEffect(() => {
    if (!checkIn || !checkOut) return
    let current = true
    const query = new URLSearchParams({ checkIn, checkOut, guests: String(guestCount), rooms: String(roomCount) })
    if (roomTypeId) query.set('roomTypeId', roomTypeId)
    apiGet<Quote>(`${base}/quote?${query}`)
      .then((q) => { if (current) { setQuote(q); setError(null) } })
      .catch((e) => { if (current) { setQuote(null); setError(errorMessage(e)) } })
    return () => { current = false }
  }, [base, roomTypeId, checkIn, checkOut, guestCount, roomCount, refresh, errorMessage])

  const clear = () => {
    setCheckIn(null)
    setCheckOut(null)
    setQuote(null)
    setError(null)
  }

  const pick = (day: string) => {
    setQuote(null)
    setError(null)
    if (checkIn && !checkOut && day > checkIn) {
      setCheckOut(day)
    } else {
      setCheckIn(day)
      setCheckOut(null)
    }
  }

  const unit = calendar?.units.find((u) => u.roomTypeId === roomTypeId)
  const nights = new Map(unit?.nights.map((n) => [n.date, n]))
  const pricing = unit?.pricing
  const fromPrice = pricing && formatKz(Math.min(pricing.basePrice, pricing.weekendPrice ?? Infinity))
  const total = quote?.available ? quote.total : null
  const roomName = listing.roomTypes.find((r) => r.id === roomTypeId)?.name
  const choosingCheckOut = Boolean(checkIn && !checkOut)

  return (
    <div className="listing-columns">
      <div className="listing-intro">{intro}</div>

      <section id="datas" className="stay">
        <h2>{t('stay.title')}</h2>
        {!isHome && listing.roomTypes.length > 1 && (
          <div className="form">
            <label>
              {t('stay.room')}
              <select value={roomTypeId ?? ''} onChange={(e) => { setRoomTypeId(e.target.value); setQuote(null) }}>
                {listing.roomTypes.map((r) => <option key={r.id} value={r.id}>{r.name}</option>)}
              </select>
            </label>
          </div>
        )}
        {!calendar && error && <p className="error" role="alert">{error}</p>}
        {unit && !pricing && <p className="muted">{t('stay.noPrice')}</p>}
        {calendar && pricing && (
          <>
            <p className="muted">{t('stay.pickHint')}</p>
            <MonthGrid
              month={month}
              today={calendar.today}
              onMonth={setMonth}
              onPick={pick}
              // A full night can still be the day of check-out.
              isDisabled={(d) => d < calendar.today || (!nights.get(d)?.available && !(choosingCheckOut && checkIn && d > checkIn))}
              isSelected={(d) => d === checkIn || Boolean(checkIn && checkOut && d >= checkIn && d <= checkOut)}
              day={(d) => {
                const night = nights.get(d)
                if (!night || d < calendar.today) return {}
                const part = !checkIn || !checkOut ? '' : d === checkIn ? 'first' : d === checkOut ? 'last' : d > checkIn && d < checkOut ? 'between' : ''
                return night.available && night.price !== null
                  ? { className: part, label: formatKz(night.price), content: <CellPrice amount={night.price} /> }
                  : { className: `closed ${part}`, label: t('stay.unavailable') }
              }}
            />
          </>
        )}
      </section>

      {/* Phones: stays at the bottom of the screen until the card below comes into view */}
      {fromPrice && (
        <div className="stay-bar">
          <p>{total === null ? <>{t('price.from')} <strong>{fromPrice}</strong></> : <>{t('stay.total')} <strong>{formatKz(total)}</strong></>}</p>
          {total === null
            ? <a className="button accent" href="#datas">{t('stay.pickDates')}</a>
            : <a className="button accent" href="#reservar">{t('booking.request')}</a>}
        </div>
      )}

      <aside id="reservar" className="stay-card">
        {calendar && pricing && (
          <div className="form">
            <p className="stay-price">{t('price.from')} <strong>{fromPrice}</strong> {t('price.perNight')}</p>
            <dl className="stay-dates">
              <div><dt>{t('stay.checkIn')}</dt><dd>{checkIn ? formatDay(checkIn, i18n.language) : '–'}</dd></div>
              <div><dt>{t('stay.checkOut')}</dt><dd>{checkOut ? formatDay(checkOut, i18n.language) : '–'}</dd></div>
            </dl>
            <label>
              {t('stay.guests')}
              <input type="number" min={1} max={1000} value={guests} onChange={(e) => setGuests(e.target.value)} />
            </label>
            {!isHome && (
              <label>
                {t('stay.rooms')}
                <input type="number" min={1} max={100} value={rooms} onChange={(e) => setRooms(e.target.value)} />
              </label>
            )}
            <div aria-live="polite">
              {error && <p className="error" role="alert">{error}</p>}
              {quote?.reason && <p className="error">{t(`stay.reasons.${quote.reason}`, { count: quote.minStay })}</p>}
              {quote?.available && quote.subtotal !== null && quote.total !== null && (
                <dl className="quote">
                  <div><dt>{t('stay.nights', { count: quote.nights.length })}{roomCount > 1 && ` × ${t('host.rooms.count', { count: roomCount })}`}</dt><dd>{formatKz(quote.subtotal)}</dd></div>
                  {quote.cleaningFee > 0 && <div><dt>{t('stay.cleaningFee')}</dt><dd>{formatKz(quote.cleaningFee)}</dd></div>}
                  <div className="total"><dt>{t('stay.total')}</dt><dd>{formatKz(quote.total)}</dd></div>
                </dl>
              )}
            </div>
            {total !== null && checkIn && checkOut && (
              <RequestToBook
                stay={{
                  propertyId: listing.id, roomTypeId, checkIn, checkOut, rooms: roomCount, guests: guestCount, expectedTotal: total,
                }}
                onChanged={() => setRefresh((n) => n + 1)}
              />
            )}
          </div>
        )}
        {listing.whatsapp && (
          <WhatsAppLink
            number={listing.whatsapp}
            title={listing.title}
            listingId={listing.id}
            stay={{ room: roomName ? `${roomCount} × ${roomName}` : null, checkIn, checkOut, guests: guestCount, total }}
          />
        )}
        {checkIn && <button type="button" className="link" onClick={clear}>{t('stay.clear')}</button>}
        <div className="stay-questions">
          <p>{t('messages.questions')}</p>
          <MessageButton about={{ propertyId: listing.id }} label={t('messages.toOwner')} />
          <p className="hint">{t('listing.payOnArrival')}</p>
        </div>
      </aside>

      <div className="listing-more">{children}</div>
    </div>
  )
}
