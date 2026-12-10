import { useTranslation } from 'react-i18next'
import { apiPost } from '../../shared/api/client'
import { ReasonForm } from '../booking/ReasonForm'
import type { ListingStatus } from '../listing/types'

interface Props {
  propertyId: string
  status: ListingStatus
  busy: boolean
  act: (step: () => Promise<unknown>) => Promise<void>
}

/** Takes a live listing offline for a while, or brings it back. */
export function PauseControl({ propertyId, status, busy, act }: Props) {
  const { t } = useTranslation()
  const path = `/api/v1/admin/properties/${propertyId}`
  if (status === 'PAUSED') {
    return (
      <button type="button" className="secondary" disabled={busy} onClick={() => void act(() => apiPost(`${path}/resume`))}>
        {t('admin.resume')}
      </button>
    )
  }
  if (status !== 'APPROVED') return null
  return (
    <ReasonForm
      action={t('admin.pause')}
      hint={t('admin.pauseHint')}
      required
      busy={busy}
      onSubmit={(reason) => void act(() => apiPost(`${path}/pause`, { reason }))}
    />
  )
}
