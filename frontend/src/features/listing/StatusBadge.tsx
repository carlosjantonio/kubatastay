import { useTranslation } from 'react-i18next'
import type { ListingStatus } from './types'

export function StatusBadge({ status }: { status: ListingStatus }) {
  const { t } = useTranslation()
  return <span className={`badge badge-${status.toLowerCase()}`}>{t(`listing.status.${status}`)}</span>
}
