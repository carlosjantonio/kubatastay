import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useParams } from 'react-router'
import { apiGet, apiPut } from '../../shared/api/client'
import { useErrorMessage } from '../auth/useErrorMessage'
import { addDays, addMonths, daysBetween, formatDay, todayInLuanda } from '../calendar/dates'
import { CellPrice } from '../calendar/CellPrice'
import { MonthGrid } from '../calendar/MonthGrid'
import { formatKz } from '../calendar/money'
import type { OwnerCalendar, Pricing } from '../calendar/types'
import type { Property } from '../listing/types'

type Unit = OwnerCalendar['units'][number]

export function PricingCalendarPage() {
  const { propertyId } = useParams()
  const { t } = useTranslation()
  const errorMessage = useErrorMessage()
  const base = `/api/v1/host/properties/${propertyId}`
  const [property, setProperty] = useState<Property | null>(null)
  const [month, setMonth] = useState(() => addMonths(todayInLuanda(), 0))
  const [calendar, setCalendar] = useState<OwnerCalendar | null>(null)
  const [unitId, setUnitId] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    apiGet<Property>(base).then(setProperty).catch((e) => setError(errorMessage(e)))
  }, [base, errorMessage])

  const fetchMonth = useCallback(
    () => apiGet<OwnerCalendar>(`${base}/calendar?from=${month}&to=${addDays(addMonths(month, 1), -1)}`),
    [base, month],
  )

  useEffect(() => {
    let current = true
    fetchMonth()
      .then((c) => current && setCalendar(c))
      .catch((e) => current && setError(errorMessage(e)))
    return () => { current = false }
  }, [fetchMonth, errorMessage])

  /** Runs a change and shows the month again. True when it worked. */
  async function run(action: () => Promise<unknown>) {
    setError(null)
    try {
      await action()
      setCalendar(await fetchMonth())
      return true
    } catch (e) {
      setError(errorMessage(e))
      return false
    }
  }

  const unit = calendar?.units.find((u) => u.roomTypeId === unitId) ?? calendar?.units[0]

  return (
    <section className="editor">
      <p><Link to={`/host/properties/${propertyId}`}>← {property?.title ?? t('host.title')}</Link></p>
      <h1>{t('calendar.title')}</h1>
      {error && <p className="error" role="alert">{error}</p>}
      {calendar && !unit && <p>{t('calendar.noRooms')}</p>}
      {calendar && calendar.units.length > 1 && (
        <div className="form">
          <label>
            {t('calendar.room')}
            <select value={unit?.roomTypeId ?? ''} onChange={(e) => setUnitId(e.target.value)}>
              {calendar.units.map((u) => <option key={u.roomTypeId} value={u.roomTypeId ?? ''}>{u.name}</option>)}
            </select>
          </label>
        </div>
      )}
      {calendar && unit && (
        <>
          {calendar.units.length === 1 && unit.roomTypeId && <p className="muted">{unit.name}</p>}
          <PricingForm key={`p-${unit.roomTypeId}`} unit={unit} base={base} run={run} />
          <Nights key={`n-${unit.roomTypeId}`} unit={unit} today={calendar.today} month={month} onMonth={setMonth} base={base} run={run} />
        </>
      )}
    </section>
  )
}

interface SectionProps {
  unit: Unit
  base: string
  run: (action: () => Promise<unknown>) => Promise<boolean>
}

function PricingForm({ unit, base, run }: SectionProps) {
  const { t } = useTranslation()
  const [form, setForm] = useState(() => asText(unit.pricing))
  const [saved, setSaved] = useState(false)
  const [busy, setBusy] = useState(false)

  const set = (key: keyof typeof form) => (value: string) => {
    setSaved(false)
    setForm((f) => ({ ...f, [key]: value }))
  }

  const save = async (event: FormEvent) => {
    event.preventDefault()
    setBusy(true)
    setSaved(await run(() => apiPut(`${base}/pricing`, {
      roomTypeId: unit.roomTypeId,
      basePrice: Number(form.basePrice),
      weekendPrice: form.weekendPrice ? Number(form.weekendPrice) : null,
      minStay: Number(form.minStay),
      cleaningFee: Number(form.cleaningFee),
    })))
    setBusy(false)
  }

  return (
    <section>
      <h2>{t('calendar.pricingTitle')}</h2>
      {!unit.pricing && <p className="banner">{t('calendar.noPricing')}</p>}
      <form onSubmit={save} className="form">
        <div className="grid-2">
          <Amount label={t('calendar.basePrice')} value={form.basePrice} onChange={set('basePrice')} min={1} required />
          <Amount label={t('calendar.weekendPrice')} hint={t('calendar.weekendHint')} value={form.weekendPrice} onChange={set('weekendPrice')} min={1} />
          <Amount label={t('calendar.minStay')} value={form.minStay} onChange={set('minStay')} min={1} max={30} required />
          <Amount label={t('calendar.cleaningFee')} hint={t('calendar.cleaningHint')} value={form.cleaningFee} onChange={set('cleaningFee')} min={0} required />
        </div>
        <button type="submit" disabled={busy}>{t('calendar.savePricing')}</button>
        {saved && <p className="success">{t('host.saved')}</p>}
      </form>
    </section>
  )
}

const asText = (p: Pricing | null) => ({
  basePrice: p ? String(p.basePrice) : '',
  weekendPrice: p?.weekendPrice ? String(p.weekendPrice) : '',
  minStay: String(p?.minStay ?? 1),
  cleaningFee: String(p?.cleaningFee ?? 0),
})

interface AmountProps {
  label: string
  hint?: string
  value: string
  onChange: (value: string) => void
  min: number
  max?: number
  required?: boolean
}

function Amount({ label, hint, value, onChange, min, max = 100_000_000, required }: AmountProps) {
  return (
    <label>
      {label}
      <input type="number" inputMode="numeric" step={1} min={min} max={max} value={value} onChange={(e) => onChange(e.target.value)} required={required} />
      {hint && <span className="hint">{hint}</span>}
    </label>
  )
}

interface NightsProps extends SectionProps {
  today: string
  month: string
  onMonth: (month: string) => void
}

function Nights({ unit, today, month, onMonth, base, run }: NightsProps) {
  const { t, i18n } = useTranslation()
  const [range, setRange] = useState<{ from: string; to: string | null } | null>(null)
  const [price, setPrice] = useState('')
  const [units, setUnits] = useState(String(unit.unitCount))
  const [busy, setBusy] = useState(false)
  const nights = new Map(unit.nights.map((n) => [n.date, n]))
  const from = range?.from
  const to = range?.to ?? range?.from

  // First click picks the first night, the second the last; a third starts again.
  const pick = (day: string) =>
    setRange((r) => (r && !r.to && day >= r.from ? { from: r.from, to: day } : { from: day, to: null }))

  const change = async (action: string, values: { price?: number; availableUnits?: number } = {}) => {
    setBusy(true)
    const ok = await run(() => apiPut(`${base}/calendar`, { roomTypeId: unit.roomTypeId, from, to, action, ...values }))
    setBusy(false)
    if (ok) {
      setRange(null)
      setPrice('')
    }
  }

  return (
    <section>
      <h2>{t('calendar.calendarTitle')}</h2>
      <p className="hint">{t('calendar.pickHint')}</p>
      <MonthGrid
        month={month}
        today={today}
        onMonth={onMonth}
        onPick={pick}
        isDisabled={(d) => d < today}
        isSelected={(d) => Boolean(from && to && d >= from && d <= to)}
        day={(d) => {
          const night = nights.get(d)
          if (!night) return {}
          const closed = night.availableUnits === 0
          const state = closed ? t(night.bookedUnits > 0 ? 'calendar.booked' : 'calendar.closed') : unit.unitCount > 1 ? t('calendar.free', { count: night.availableUnits }) : ''
          const cost = night.price === null ? '' : formatKz(night.price)
          return {
            className: `${closed ? 'closed' : ''}${night.changed ? ' changed' : ''}`,
            label: [cost, state, night.changed && t('calendar.changed')].filter(Boolean).join(', '),
            content: <>{night.price !== null && <CellPrice amount={night.price} />}<small>{state}</small></>,
          }
        }}
      />
      {from && to && (
        <div className="form night-actions" role="group" aria-label={t('calendar.calendarTitle')}>
          <div className="row-between">
            <strong>{t('calendar.selected', { count: daysBetween(from, to) + 1, from: formatDay(from, i18n.language), to: formatDay(to, i18n.language) })}</strong>
            <button type="button" className="link" onClick={() => setRange(null)}>{t('calendar.clear')}</button>
          </div>
          <form className="inline-form" onSubmit={(e) => { e.preventDefault(); void change('SET_PRICE', { price: Number(price) }) }}>
            <Amount label={t('calendar.specialPrice')} value={price} onChange={setPrice} min={1} required />
            <button type="submit" className="button" disabled={busy || !unit.pricing}>{t('calendar.setPrice')}</button>
          </form>
          {unit.unitCount > 1 && (
            <form className="inline-form" onSubmit={(e) => { e.preventDefault(); void change('SET_AVAILABILITY', { availableUnits: Number(units) }) }}>
              <Amount label={t('calendar.units')} value={units} onChange={setUnits} min={0} max={unit.unitCount} required />
              <button type="submit" className="button" disabled={busy}>{t('calendar.setUnits')}</button>
            </form>
          )}
          <div className="actions">
            <button type="button" className="secondary" disabled={busy} onClick={() => void change('SET_AVAILABILITY', { availableUnits: 0 })}>{t('calendar.close')}</button>
            <button type="button" className="secondary" disabled={busy} onClick={() => void change('SET_AVAILABILITY', { availableUnits: unit.unitCount })}>{t('calendar.openNights')}</button>
            <button type="button" className="secondary" disabled={busy} onClick={() => void change('RESET')}>{t('calendar.reset')}</button>
          </div>
        </div>
      )}
    </section>
  )
}
