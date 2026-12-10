import { useTranslation } from 'react-i18next'
import type { BookingStatus } from './types'

export function BookingBadge({ status }: { status: BookingStatus }) {
  const { t } = useTranslation()
  return <span className={`badge booking-${status.toLowerCase()}`}>{t(`booking.status.${status}`)}</span>
}
