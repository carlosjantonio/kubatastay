import { useCallback, useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { apiGet, apiPost, apiUrl } from '../../shared/api/client'
import { useErrorMessage } from '../auth/useErrorMessage'
import type { Property } from '../listing/types'

export function AdminPage() {
  const { t } = useTranslation()
  const errorMessage = useErrorMessage()
  const [pending, setPending] = useState<Property[]>([])
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(() => {
    apiGet<Property[]>('/api/v1/admin/properties?status=PENDING_REVIEW').then(setPending).catch((e) => setError(errorMessage(e)))
  }, [errorMessage])

  useEffect(load, [load])

  async function act(path: string, body?: unknown) {
    setError(null)
    try {
      await apiPost(path, body)
      load()
    } catch (e) {
      setError(errorMessage(e))
    }
  }

  const reject = (p: Property) => {
    const reason = window.prompt(t('admin.rejectReason'))
    if (reason?.trim()) void act(`/api/v1/admin/properties/${p.id}/reject`, { reason })
  }

  return (
    <section>
      <h1>{t('admin.title')}</h1>
      <h2>{t('admin.pendingListings', { count: pending.length })}</h2>
      {error && <p className="error" role="alert">{error}</p>}
      {pending.length === 0 && <p>{t('admin.nothingPending')}</p>}
      <ul className="review-list">
        {pending.map((p) => (
          <li key={p.id} className="card review">
            <div className="thumbs">
              {p.photos.map((photo) => <img key={photo.id} src={apiUrl(photo.url)} alt="" />)}
            </div>
            <h3>{p.title}</h3>
            <p className="muted">
              {t(`listing.types.${p.type}`)} · {[p.neighbourhood, p.city, p.province].filter(Boolean).join(', ')} · {p.address}
            </p>
            <p className="pre">{p.description}</p>
            {p.roomTypes.length > 0 && (
              <p>{p.roomTypes.map((r) => `${r.name} (${r.unitCount})`).join(', ')}</p>
            )}
            <div className="actions">
              <button type="button" onClick={() => void act(`/api/v1/admin/properties/${p.id}/approve`)}>{t('admin.approve')}</button>
              <button type="button" className="secondary" onClick={() => reject(p)}>{t('admin.reject')}</button>
            </div>
          </li>
        ))}
      </ul>
    </section>
  )
}
