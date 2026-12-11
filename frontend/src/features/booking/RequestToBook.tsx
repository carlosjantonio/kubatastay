import { useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate } from 'react-router'
import { ApiError, apiPost } from '../../shared/api/client'
import { useAuth } from '../auth/AuthContext'
import { useErrorMessage } from '../auth/useErrorMessage'
import type { Booking } from './types'

export interface Stay {
  propertyId: string
  roomTypeId: string | null
  checkIn: string
  checkOut: string
  rooms: number
  guests: number
  expectedTotal: number
}

/** Sends the request, or first sends the guest to log in or verify their phone and back here. */
export function RequestToBook({ stay, onChanged }: { stay: Stay; onChanged: () => void }) {
  const { t } = useTranslation()
  const { user } = useAuth()
  const navigate = useNavigate()
  const errorMessage = useErrorMessage()
  const [message, setMessage] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  if (!user || !user.phoneVerified) {
    const query = new URLSearchParams({
      checkIn: stay.checkIn, checkOut: stay.checkOut, guests: String(stay.guests), rooms: String(stay.rooms),
    })
    if (stay.roomTypeId) query.set('roomTypeId', stay.roomTypeId)
    const state = { from: `/listings/${stay.propertyId}?${query}` }
    return user
      ? <Link className="button accent" to="/verify-phone" state={state}>{t('booking.verifyFirst')}</Link>
      : <Link className="button accent" to="/login" state={state}>{t('booking.loginFirst')}</Link>
  }

  async function submit(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    setError(null)
    try {
      const booking = await apiPost<Booking>('/api/v1/bookings', { ...stay, message })
      navigate(`/bookings/${booking.id}`)
    } catch (e) {
      setError(errorMessage(e))
      if (e instanceof ApiError && (e.code === 'booking.priceChanged' || e.code === 'booking.unavailable')) onChanged()
      setBusy(false)
    }
  }

  return (
    <form className="form" onSubmit={submit}>
      <label>
        {t('booking.message')}
        <textarea rows={3} maxLength={1000} value={message} onChange={(e) => setMessage(e.target.value)} />
      </label>
      {error && <p className="error" role="alert">{error}</p>}
      <button type="submit" className="accent" disabled={busy}>{t('booking.request')}</button>
      <p className="hint">{t('booking.requestHint')}</p>
    </form>
  )
}
