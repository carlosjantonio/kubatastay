import { useCallback, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { apiGet, apiUrl } from '../../shared/api/client'
import { useErrorMessage } from '../auth/useErrorMessage'
import { formatMoment } from '../calendar/dates'
import { NoPhoto } from '../listing/NoPhoto'
import type { Conversation } from './types'
import { usePolling } from './usePolling'

export function MessagesPage() {
  const { t, i18n } = useTranslation()
  const errorMessage = useErrorMessage()
  const [conversations, setConversations] = useState<Conversation[] | null>(null)
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(() => {
    apiGet<Conversation[]>('/api/v1/conversations')
      .then((all) => { setConversations(all); setError(null) })
      .catch((e) => setError(errorMessage(e)))
  }, [errorMessage])
  usePolling(load, 15)

  return (
    <section>
      <h1>{t('nav.messages')}</h1>
      {error && <p className="error" role="alert">{error}</p>}
      {conversations?.length === 0 && <p>{t('messages.none')}</p>}
      <ul className="cards">
        {conversations?.map((c) => (
          <li key={c.id} className={`card conversation${c.unread > 0 ? ' unread' : ''}`}>
            {c.photoUrl ? <img src={apiUrl(c.photoUrl)} alt="" /> : <NoPhoto />}
            <div>
              <div className="row-between">
                <Link to={`/messages/${c.id}`}>{c.otherName}</Link>
                {c.lastMessageAt && <span className="hint">{formatMoment(c.lastMessageAt, i18n.language)}</span>}
              </div>
              <p className="muted">{c.propertyTitle}</p>
              <p className="excerpt">{c.lastMessage}</p>
            </div>
            {c.unread > 0 && <span className="count" aria-label={t('messages.new', { count: c.unread })}>{c.unread}</span>}
          </li>
        ))}
      </ul>
    </section>
  )
}
