import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { apiPost, apiUrl } from '../../shared/api/client'
import { ReasonForm } from '../booking/ReasonForm'
import { StatusBadge } from '../listing/StatusBadge'
import { Contact } from './Contact'
import { PauseControl } from './PauseControl'
import type { AdminListing } from './types'
import { useAdminData } from './useAdminData'

const FILTERS = ['PENDING_REVIEW', 'APPROVED', 'PAUSED', 'REJECTED'] as const

export function AdminListingsPage() {
  const { t } = useTranslation()
  const [status, setStatus] = useState<(typeof FILTERS)[number]>('PENDING_REVIEW')
  const { data, error, busy, act } = useAdminData<AdminListing[]>(`/api/v1/admin/properties?status=${status}`)

  return (
    <>
      <div className="view-switch filters">
        {FILTERS.map((f) => (
          <button key={f} type="button" aria-pressed={f === status} onClick={() => setStatus(f)}>{t(`listing.status.${f}`)}</button>
        ))}
      </div>
      {error && <p className="error" role="alert">{error}</p>}
      {data?.length === 0 && <p>{t('admin.noListings')}</p>}
      <ul className="review-list">
        {data?.map(({ property: p, owner }) => (
          <li key={p.id} className="card review">
            <div className="thumbs">
              {p.photos.map((photo) => <img key={photo.id} src={apiUrl(photo.url)} alt="" loading="lazy" />)}
            </div>
            <div className="row-between">
              <h2>{p.status === 'APPROVED' ? <Link to={`/listings/${p.id}`}>{p.title}</Link> : p.title}</h2>
              <StatusBadge status={p.status} />
            </div>
            <p className="muted">
              {t(`listing.types.${p.type}`)} · {[p.neighbourhood, p.city, p.province].filter(Boolean).join(', ')} · {p.address}
            </p>
            <Contact label={t('booking.host')} {...owner} />
            {p.pauseReason && <p>{t('booking.reason')}: {p.pauseReason}</p>}
            {p.status === 'REJECTED' && p.rejectionReason && <p>{t('booking.reason')}: {p.rejectionReason}</p>}
            {p.status === 'PENDING_REVIEW' && (
              <>
                <p className="pre">{p.description}</p>
                {p.roomTypes.length > 0 && <p>{p.roomTypes.map((r) => `${r.name} (${r.unitCount})`).join(', ')}</p>}
                {!owner.verified && (
                  <p className="notice">{t('admin.unverified')} <Link to="/admin/verifications">{t('admin.tabs.verifications')}</Link></p>
                )}
              </>
            )}
            <div className="actions">
              {p.status === 'PENDING_REVIEW' && (
                <>
                  <button type="button" disabled={busy || !owner.verified} onClick={() => void act(() => apiPost(`/api/v1/admin/properties/${p.id}/approve`))}>
                    {t('admin.approve')}
                  </button>
                  <ReasonForm
                    action={t('admin.reject')}
                    hint={t('admin.ownerReads')}
                    required
                    busy={busy}
                    onSubmit={(reason) => void act(() => apiPost(`/api/v1/admin/properties/${p.id}/reject`, { reason }))}
                  />
                </>
              )}
              <PauseControl propertyId={p.id} status={p.status} busy={busy} act={act} />
            </div>
          </li>
        ))}
      </ul>
    </>
  )
}
