import type { ComponentProps } from 'react'
import { useTranslation } from 'react-i18next'

type Props = Omit<ComponentProps<'input'>, 'type' | 'value'> & { type?: 'date' | 'time'; value: string }

/** A date or time field. Safari fills an empty one with today or now, as if it were chosen, so this says it is empty. */
export function DateInput({ type = 'date', value, ...input }: Props) {
  const { t } = useTranslation()
  return (
    <span className={value ? 'date-input' : 'date-input empty'}>
      <input type={type} value={value} {...input} />
      {!value && <span aria-hidden="true">{t(type === 'date' ? 'calendar.chooseDate' : 'calendar.chooseTime')}</span>}
    </span>
  )
}
