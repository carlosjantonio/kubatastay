import { useEffect, useState } from 'react'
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
import type { PublicProperty } from './types'
import { WhatsAppLink } from './WhatsAppLink'

/** The field keeps what is typed, even when empty; the quote uses a whole number in range. */
const clamp = (text: string, max: number) => Math.min(max, Math.max(1, Math.trunc(Number(text)) || 1))

/** Shows free nights and what a stay costs, and lets the guest ask for it. */
export function StayPicker({ listing }: { listing: PublicProperty }) {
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
  if (!calendar || !unit) return null
  const nights = new Map(unit.nights.map((n) => [n.date, n]))
  const roomName = listing.roomTypes.find((r) => r.id === roomTypeId)?.name
  const whatsapp = listing.whatsapp && (
    <WhatsAppLink
      number={listing.whatsapp}
      title={listing.title}
      listingId={listing.id}
      stay={{
        room: roomName ? `${roomCount} × ${roomName}` : null,
        checkIn,
        checkOut,
        guests: guestCount,
        total: quote?.available ? quote.total : null,
      }}
    />
  )
  const choosingCheckOut = Boolean(checkIn && !checkOut)

  return (
    <section className="stay">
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
      {!unit.pricing ? <><p className="muted">{t('stay.noPrice')}</p>{whatsapp}</> : (
        <>
          <p><strong>{t('stay.from', { price: formatKz(Math.min(unit.pricing.basePrice, unit.pricing.weekendPrice ?? Infinity)) })}</strong></p>
          <p className="hint">{t('stay.pickHint')}</p>
          <div className="stay-columns">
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
                return night.available && night.price !== null
                  ? { label: formatKz(night.price), content: <CellPrice amount={night.price} /> }
                  : { className: 'closed', label: t('stay.unavailable') }
              }}
            />
            <div className="form stay-summary">
              <div className="row-between"><span>{t('stay.checkIn')}</span><strong>{checkIn ? formatDay(checkIn, i18n.language) : '–'}</strong></div>
              <div className="row-between"><span>{t('stay.checkOut')}</span><strong>{checkOut ? formatDay(checkOut, i18n.language) : '–'}</strong></div>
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
              {quote?.available && quote.total !== null && checkIn && checkOut && (
                <RequestToBook
                  stay={{
                    propertyId: listing.id, roomTypeId, checkIn, checkOut, rooms: roomCount, guests: guestCount, expectedTotal: quote.total,
                  }}
                  onChanged={() => setRefresh((n) => n + 1)}
                />
              )}
              {whatsapp}
              {checkIn && <button type="button" className="link" onClick={clear}>{t('stay.clear')}</button>}
            </div>
          </div>
        </>
      )}
    </section>
  )
}
