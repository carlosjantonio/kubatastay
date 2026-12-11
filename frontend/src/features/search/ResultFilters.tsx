import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { FILTERS, type Filters } from './filters'

interface Props {
  filters: Filters
  onChange: (changes: Partial<Filters>) => void
  onClear: () => void
}

/** Type and price, which apply as soon as they are chosen. */
export function ResultFilters({ filters, onChange, onClear }: Props) {
  const { t } = useTranslation()
  return (
    <div className="pills">
      <select className="pill" aria-label={t('search.type')} value={filters.type} onChange={(e) => onChange({ type: e.target.value })}>
        <option value="">{t('search.type')}: {t('search.anyType')}</option>
        <option value="ROOM">{t('search.ROOM')}</option>
        <option value="HOME">{t('search.HOME')}</option>
      </select>
      {(['minPrice', 'maxPrice'] as const).map((key) => (
        <PricePill key={`${key}|${filters[key]}`} name={key} initial={filters[key]} onDone={(value) => onChange({ [key]: value })} />
      ))}
      {FILTERS.some((key) => filters[key]) && (
        <button type="button" className="link" onClick={onClear}>{t('search.clear')}</button>
      )}
    </div>
  )
}

/** Waits until the number is finished: with Enter, or by leaving the field. */
function PricePill({ name, initial, onDone }: { name: 'minPrice' | 'maxPrice'; initial: string; onDone: (value: string) => void }) {
  const { t } = useTranslation()
  const [value, setValue] = useState(initial)
  return (
    <label className="pill">
      {t(`search.short.${name}`)}
      <input
        type="number"
        min={0}
        step={1}
        placeholder="Kz"
        aria-label={t(`search.${name}`)}
        value={value}
        onChange={(e) => setValue(e.target.value)}
        onKeyDown={(e) => { if (e.key === 'Enter') e.currentTarget.blur() }}
        onBlur={(e) => { if (value !== initial && e.currentTarget.reportValidity()) onDone(value) }}
      />
    </label>
  )
}
