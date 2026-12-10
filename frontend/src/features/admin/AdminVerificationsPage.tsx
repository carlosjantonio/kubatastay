import { useTranslation } from 'react-i18next'
import { apiPost } from '../../shared/api/client'
import { ReasonForm } from '../booking/ReasonForm'
import { formatMoment } from '../calendar/dates'
import { Contact } from './Contact'
import { DocumentView } from './DocumentView'
import type { HostDocuments } from './types'
import { useAdminData } from './useAdminData'

export function AdminVerificationsPage() {
  const { t, i18n } = useTranslation()
  const { data, error, busy, act } = useAdminData<HostDocuments[]>('/api/v1/admin/verifications')
  return (
    <>
      <p className="muted">{t('admin.verifyHint')}</p>
      {error && <p className="error" role="alert">{error}</p>}
      {data?.length === 0 && <p>{t('admin.noVerifications')}</p>}
      <ul className="cards">
        {data?.map((v) => {
          const path = `/api/v1/admin/verifications/${v.ownerId}`
          return (
            <li key={v.ownerId} className="card booking">
              <div className="row-between">
                <h2>{v.ownerName}</h2>
                <span className="hint">{t('admin.sentAt', { when: formatMoment(v.submittedAt, i18n.language) })}</span>
              </div>
              <Contact label={t('admin.contact')} phone={v.ownerPhone} email={v.ownerEmail} />
              {/* A new request must not show the files of the one before */}
              <div className="documents" key={v.submittedAt}>
                <DocumentView path={`${path}/documents/ID`} label={t(`verification.idTypes.${v.idType}`)} pdf={v.idContentType === 'application/pdf'} />
                <DocumentView path={`${path}/documents/PROOF`} label={t('verification.proof')} pdf={v.proofContentType === 'application/pdf'} />
              </div>
              <div className="actions">
                <button type="button" disabled={busy} onClick={() => void act(() => apiPost(`${path}/approve`))}>{t('admin.approve')}</button>
                <ReasonForm
                  action={t('admin.reject')}
                  hint={t('admin.rejectDocumentsHint')}
                  required
                  busy={busy}
                  onSubmit={(reason) => void act(() => apiPost(`${path}/reject`, { reason }))}
                />
              </div>
            </li>
          )
        })}
      </ul>
    </>
  )
}
