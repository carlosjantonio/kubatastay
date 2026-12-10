import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { apiPut } from '../../shared/api/client'
import { formatDay, todayInLuanda } from '../calendar/dates'
import { AdminSearch } from './AdminSearch'
import { Contact } from './Contact'
import { Pager } from './Pager'
import { TrialForm } from './TrialForm'
import type { Owner, Page } from './types'
import { useAdminData } from './useAdminData'

export function AdminOwnersPage() {
  const { t, i18n } = useTranslation()
  const [filter, setFilter] = useState({ q: '', page: 0 })
  const query = new URLSearchParams({ q: filter.q, page: String(filter.page) })
  const { data, error, busy, act } = useAdminData<Page<Owner>>(`/api/v1/admin/owners?${query}`)
  const today = todayInLuanda()

  return (
    <>
      <AdminSearch label={t('admin.searchOwners')} onSearch={(q) => setFilter({ q, page: 0 })} />
      {error && <p className="error" role="alert">{error}</p>}
      {data && <p className="muted">{t('admin.ownerCount', { count: data.total })}</p>}
      <ul className="cards">
        {data?.items.map((o) => (
          <li key={o.id} className="card booking">
            <div className="row-between">
              <strong>{o.name}</strong>
              <span className={`badge verification-${(o.verification ?? 'none').toLowerCase()}`}>{t(`verification.status.${o.verification ?? 'NONE'}`)}</span>
            </div>
            <Contact label={t('admin.contact')} phone={o.phone} email={o.email} />
            <p>{t('trial.liveListings')}: {o.liveListings} · {t('trial.confirmed')}: {o.confirmedThisMonth}</p>
            <p>
              {o.trialEndsOn
                ? t(o.trialEndsOn < today ? 'admin.trialEnded' : 'admin.trialUntil', { end: formatDay(o.trialEndsOn, i18n.language) })
                : t('trial.status.NOT_STARTED')}
            </p>
            {o.trialEndsOn && (
              <div className="actions">
                <TrialForm
                  key={o.trialEndsOn}
                  endsOn={o.trialEndsOn}
                  busy={busy}
                  onSave={(endsOn) => void act(() => apiPut(`/api/v1/admin/owners/${o.id}/trial`, { endsOn }))}
                />
              </div>
            )}
          </li>
        ))}
      </ul>
      {data && <Pager page={data} onChange={(page) => setFilter((f) => ({ ...f, page }))} />}
    </>
  )
}
