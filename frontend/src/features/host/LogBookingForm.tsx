import { useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { apiPost } from '../../shared/api/client'
import { DateInput } from '../../shared/DateInput'
import { useErrorMessage } from '../auth/useErrorMessage'
import { LOGGED_SOURCES, type Booking } from '../booking/types'
import { addDays, todayInLuanda } from '../calendar/dates'
import type { Property } from '../listing/types'

interface Props {
  listings: Property[]
  onLogged: (booking: Booking) => void
  onClose: () => void
}

/** Writes down a booking agreed on WhatsApp or by phone, so the calendar stays right. */
export function LogBookingForm({ listings, onLogged, onClose }: Props) {
  const { t } = useTranslation()
  const errorMessage = useErrorMessage()
  const today = todayInLuanda()
  const [propertyId, setPropertyId] = useState(listings[0].id)
  const [roomTypeId, setRoomTypeId] = useState<string | null>(null)
  const [form, setForm] = useState({
    source: 'WHATSAPP', guestName: '', guestPhone: '', guestEmail: '', checkIn: '', checkOut: '', rooms: '1', guests: '1', total: '', note: '',
  })
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const listing = listings.find((p) => p.id === propertyId) ?? listings[0]
  const room = listing.roomTypes.find((r) => r.id === roomTypeId) ?? listing.roomTypes[0]
  const field = (key: keyof typeof form) => ({
    value: form[key],
    onChange: (e: { target: { value: string } }) => setForm((f) => ({ ...f, [key]: e.target.value })),
  })

  async function submit(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    setError(null)
    try {
      onLogged(await apiPost<Booking>(`/api/v1/host/properties/${listing.id}/bookings`, {
        ...form,
        roomTypeId: room?.id ?? null,
        guestEmail: form.guestEmail || null,
        rooms: room ? Number(form.rooms) : 1,
        guests: Number(form.guests),
        total: form.total ? Number(form.total) : null,
      }))
    } catch (e) {
      setError(errorMessage(e))
      setBusy(false)
    }
  }

  return (
    <form className="form editor log-booking" onSubmit={submit}>
      <h2>{t('booking.log.title')}</h2>
      <p className="hint">{t('booking.log.hint')}</p>
      <div className="grid-2">
        <label>
          {t('booking.log.listing')}
          <select value={listing.id} onChange={(e) => setPropertyId(e.target.value)}>
            {listings.map((p) => <option key={p.id} value={p.id}>{p.title}</option>)}
          </select>
        </label>
        {room && (
          <label>
            {t('stay.room')}
            <select value={room.id} onChange={(e) => setRoomTypeId(e.target.value)}>
              {listing.roomTypes.map((r) => <option key={r.id} value={r.id}>{r.name}</option>)}
            </select>
          </label>
        )}
        <label>
          {t('booking.log.source')}
          <select {...field('source')}>
            {LOGGED_SOURCES.map((s) => <option key={s} value={s}>{t(`booking.sources.${s}`)}</option>)}
          </select>
        </label>
        <label>{t('booking.log.guestName')}<input {...field('guestName')} maxLength={120} required /></label>
        <label>{t('booking.log.guestPhone')}<input type="tel" {...field('guestPhone')} maxLength={30} /></label>
        <label>
          {t('booking.log.guestEmail')}
          <input type="email" {...field('guestEmail')} maxLength={254} />
          <span className="hint">{t('booking.log.emailHint')}</span>
        </label>
        <label>{t('stay.checkIn')}<DateInput min={today} {...field('checkIn')} required /></label>
        <label>{t('stay.checkOut')}<DateInput min={form.checkIn ? addDays(form.checkIn, 1) : today} {...field('checkOut')} required /></label>
        {room && <label>{t('stay.rooms')}<input type="number" min={1} max={room.unitCount} {...field('rooms')} required /></label>}
        <label>{t('stay.guests')}<input type="number" min={1} max={1000} {...field('guests')} required /></label>
        <label>
          {t('booking.log.total')}
          <input type="number" min={0} step={1} {...field('total')} />
          <span className="hint">{t('booking.log.totalHint')}</span>
        </label>
        <label>{t('booking.log.note')}<input {...field('note')} maxLength={1000} /></label>
      </div>
      {error && <p className="error" role="alert">{error}</p>}
      <div className="actions">
        <button type="submit" disabled={busy}>{t('booking.log.save')}</button>
        <button type="button" className="secondary" onClick={onClose}>{t('booking.back')}</button>
      </div>
    </form>
  )
}
