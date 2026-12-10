import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { apiGet, apiUrl } from '../../shared/api/client'
import { StatusBadge } from '../listing/StatusBadge'
import type { Property } from '../listing/types'

export function HostDashboardPage() {
  const { t } = useTranslation()
  const [listings, setListings] = useState<Property[] | null>(null)

  useEffect(() => {
    apiGet<Property[]>('/api/v1/host/properties').then(setListings).catch(() => setListings([]))
  }, [])

  return (
    <section>
      <div className="row-between">
        <h1>{t('host.title')}</h1>
        <Link className="button" to="/host/properties/new">{t('host.newListing')}</Link>
      </div>
      {listings?.length === 0 && <p>{t('host.empty')}</p>}
      <ul className="cards">
        {listings?.map((p) => (
          <li key={p.id} className="card">
            {p.photos[0] ? <img src={apiUrl(p.photos[0].url)} alt="" /> : <div className="no-photo" />}
            <div>
              <Link to={`/host/properties/${p.id}`}><strong>{p.title}</strong></Link>
              <p className="muted">{t(`listing.types.${p.type}`)} · {p.city}</p>
              <StatusBadge status={p.status} />{' '}
              <Link to={`/host/properties/${p.id}/calendar`}>{t('calendar.open')}</Link>
              {p.status === 'REJECTED' && p.rejectionReason && (
                <p className="error">{t('host.rejectedBecause', { reason: p.rejectionReason })}</p>
              )}
            </div>
          </li>
        ))}
      </ul>
    </section>
  )
}
