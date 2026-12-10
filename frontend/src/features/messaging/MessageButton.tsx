import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useLocation, useNavigate } from 'react-router'
import { apiPost } from '../../shared/api/client'
import { useAuth } from '../auth/AuthContext'
import { useErrorMessage } from '../auth/useErrorMessage'
import type { ConversationDetails } from './types'

interface Props {
  /** What the chat is about: a live listing, or a booking of yours. */
  about: { propertyId: string } | { bookingId: string }
  label: string
}

/** Opens the chat with the other side, after logging in or verifying the phone when needed. */
export function MessageButton({ about, label }: Props) {
  const { t } = useTranslation()
  const { user } = useAuth()
  const location = useLocation()
  const navigate = useNavigate()
  const errorMessage = useErrorMessage()
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const state = { from: location.pathname + location.search }
  if (!user) return <Link className="button secondary" to="/login" state={state}>{t('messages.loginFirst')}</Link>
  if ('propertyId' in about && !user.phoneVerified) {
    return <Link className="button secondary" to="/verify-phone" state={state}>{t('messages.verifyFirst')}</Link>
  }

  async function open() {
    setBusy(true)
    setError(null)
    try {
      const { conversation } = await apiPost<ConversationDetails>('/api/v1/conversations', about)
      navigate(`/messages/${conversation.id}`)
    } catch (e) {
      setError(errorMessage(e))
      setBusy(false)
    }
  }

  return (
    <>
      <button type="button" className="button secondary" disabled={busy} onClick={() => void open()}>{label}</button>
      {error && <p className="error" role="alert">{error}</p>}
    </>
  )
}
