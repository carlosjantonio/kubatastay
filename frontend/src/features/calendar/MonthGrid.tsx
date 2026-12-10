import type { ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { addDays, addMonths, formatDay, formatMonth, weekday, weekdayNames } from './dates'

interface Props {
  /** First day of the month shown. */
  month: string
  today: string
  onMonth: (month: string) => void
  onPick: (day: string) => void
  isDisabled: (day: string) => boolean
  isSelected: (day: string) => boolean
  /** Extra class and text for a day. */
  day: (day: string) => { className?: string; label?: string; content?: ReactNode }
}

export function MonthGrid({ month, today, onMonth, onPick, isDisabled, isSelected, day }: Props) {
  const { t, i18n } = useTranslation()
  const end = addMonths(month, 1)
  const days: string[] = []
  for (let d = month; d < end; d = addDays(d, 1)) days.push(d)

  return (
    <div className="month">
      <div className="row-between">
        <button type="button" className="link" disabled={month <= today} onClick={() => onMonth(addMonths(month, -1))} aria-label={t('calendar.previous')}>←</button>
        <strong aria-live="polite">{formatMonth(month, i18n.language)}</strong>
        <button type="button" className="link" onClick={() => onMonth(end)} aria-label={t('calendar.next')}>→</button>
      </div>
      <div className="month-grid">
        {weekdayNames(i18n.language).map((name) => <span key={name} className="weekday">{name}</span>)}
        {days.map((d, i) => {
          const { className = '', label, content } = day(d)
          return (
            <button
              key={d}
              type="button"
              className={`day ${className}${isSelected(d) ? ' selected' : ''}`}
              style={i === 0 ? { gridColumnStart: weekday(d) + 1 } : undefined}
              disabled={isDisabled(d)}
              aria-pressed={isSelected(d)}
              aria-label={[formatDay(d, i18n.language), label].filter(Boolean).join(', ')}
              onClick={() => onPick(d)}
            >
              <span>{Number(d.slice(8))}</span>
              {content}
            </button>
          )
        })}
      </div>
    </div>
  )
}
