import { useCallback, useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { NavLink, useLocation } from 'react-router'
import { apiGet } from '../../shared/api/client'
import { READ_EVENT } from './readEvent'
import { usePolling } from './usePolling'

/** The menu entry, with how many conversations have something new. */
export function MessagesLink() {
  const { t } = useTranslation()
  const { pathname } = useLocation()
  const [unread, setUnread] = useState(0)

  const check = useCallback(() => {
    void pathname // Moving to another page asks again, so a chat just read stops counting.
    apiGet<{ count: number }>('/api/v1/conversations/unread').then((r) => setUnread(r.count)).catch(() => {})
  }, [pathname])
  usePolling(check, 20)
  useEffect(() => {
    window.addEventListener(READ_EVENT, check)
    return () => window.removeEventListener(READ_EVENT, check)
  }, [check])

  return (
    <NavLink to="/messages">
      {t('nav.messages')}
      {unread > 0 && <span className="count" aria-label={t('messages.unread', { count: unread })}>{unread}</span>}
    </NavLink>
  )
}
