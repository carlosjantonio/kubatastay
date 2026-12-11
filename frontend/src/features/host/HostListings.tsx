import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { apiUrl } from '../../shared/api/client'
import { NoPhoto } from '../listing/NoPhoto'
import { StatusBadge } from '../listing/StatusBadge'
import type { Property } from '../listing/types'

export function HostListings({ listings }: { listings: Property[] }) {
  const { t } = useTranslation()
  return (
    <section>
      <div className="row-between">
        <h2>{t('host.title')}</h2>
        <Link className="button secondary" to="/host/properties/new">{t('host.newListing')}</Link>
      </div>
      {listings.length === 0 && <p>{t('host.empty')}</p>}
      <ul className="own-listings">
        {listings.map((p) => (
          <li key={p.id}>
            {p.photos[0] ? <img src={apiUrl(p.photos[0].url)} alt="" /> : <NoPhoto />}
            <div>
              <Link to={`/host/properties/${p.id}`}><strong>{p.title}</strong></Link>
              <p className="muted">{t(`listing.types.${p.type}`)} · {p.city}</p>
              <StatusBadge status={p.status} />{' '}
              <Link to={`/host/properties/${p.id}/calendar`}>{t('calendar.open')}</Link>
              {p.status === 'REJECTED' && p.rejectionReason && (
                <p className="error">{t('host.rejectedBecause', { reason: p.rejectionReason })}</p>
              )}
              {p.status === 'PAUSED' && <p className="error">{t('host.pausedBecause', { reason: p.pauseReason })}</p>}
            </div>
          </li>
        ))}
      </ul>
    </section>
  )
}
