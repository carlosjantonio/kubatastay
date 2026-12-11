import { useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { DateInput } from '../../shared/DateInput'
import { addDays, todayInLuanda } from '../calendar/dates'
import type { Filters } from './filters'

type Stay = Pick<Filters, 'q' | 'checkIn' | 'checkOut' | 'guests'>

/** Where, when and how many. The other filters stand above the results. */
export function SearchBar({ initial, onSearch }: { initial: Stay; onSearch: (stay: Stay) => void }) {
  const { t } = useTranslation()
  const [form, setForm] = useState<Stay>({
    q: initial.q, checkIn: initial.checkIn, checkOut: initial.checkOut, guests: initial.guests,
  })
  const today = todayInLuanda()
  const set = (key: keyof Stay) => (event: { target: { value: string } }) =>
    setForm((f) => ({ ...f, [key]: event.target.value }))

  const submit = (event: FormEvent) => {
    event.preventDefault()
    onSearch(form)
  }

  return (
    <form onSubmit={submit} className="search-bar" role="search">
      <div className="search-fields">
        <label className="where">
          {t('search.place')}
          <input type="search" value={form.q} onChange={set('q')} placeholder={t('search.placeholder')} maxLength={100} />
        </label>
        <label>
          {t('search.checkIn')}
          <DateInput value={form.checkIn} min={today} onChange={set('checkIn')} required={form.checkOut !== ''} />
        </label>
        <label>
          {t('search.checkOut')}
          <DateInput value={form.checkOut} min={addDays(form.checkIn || today, 1)} onChange={set('checkOut')} required={form.checkIn !== ''} />
        </label>
        <label className="guests">
          {t('search.guests')}
          <input type="number" min={1} max={50} value={form.guests} placeholder="1" onChange={set('guests')} />
        </label>
      </div>
      <button type="submit">{t('search.submit')}</button>
    </form>
  )
}
