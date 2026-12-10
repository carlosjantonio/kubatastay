import { useTranslation } from 'react-i18next'
import { formatDay } from '../calendar/dates'
import { formatKz } from '../calendar/money'

interface Props {
  number: string
  title: string
  listingId: string
  /** What the guest has chosen so far; the message mentions only what is known. */
  stay?: {
    room: string | null
    checkIn: string | null
    checkOut: string | null
    guests: number
    total: number | null
  }
}

/** Opens a WhatsApp chat with the owner, with the message already written. The guest still presses send. */
export function WhatsAppLink({ number, title, listingId, stay }: Props) {
  const { t, i18n } = useTranslation()
  const lines = [t('whatsapp.hello', { title })]
  if (stay?.checkIn && stay.checkOut) {
    if (stay.room) lines.push(t('whatsapp.room', { room: stay.room }))
    lines.push(
      t('whatsapp.dates', { from: formatDay(stay.checkIn, i18n.language), to: formatDay(stay.checkOut, i18n.language) }),
      t('whatsapp.guests', { count: stay.guests }),
    )
    if (stay.total !== null) lines.push(t('whatsapp.total', { total: formatKz(stay.total) }))
  }
  lines.push(`${window.location.origin}/listings/${listingId}`)
  // wa.me wants the country code and digits only.
  const href = `https://wa.me/${number.replace(/\D/g, '')}?text=${encodeURIComponent(lines.join('\n'))}`
  return <a className="button whatsapp" href={href} target="_blank" rel="noopener noreferrer">{t('whatsapp.button')}</a>
}
