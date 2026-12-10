import { useCallback, useLayoutEffect, useRef, useState, type FormEvent, type KeyboardEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useParams } from 'react-router'
import { apiGet, apiPost } from '../../shared/api/client'
import { useErrorMessage } from '../auth/useErrorMessage'
import { BookingBadge } from '../booking/BookingBadge'
import { formatDay, formatMoment } from '../calendar/dates'
import { READ_EVENT } from './readEvent'
import type { ConversationDetails, Message } from './types'
import { usePolling } from './usePolling'

/** The API sends at most this many messages at a time. */
const PAGE = 50

/** Adds messages that are not there yet and keeps them in order. */
const merge = (old: Message[], more: Message[]) =>
  [...new Map([...old, ...more].map((m) => [m.id, m])).values()].sort((a, b) => a.id - b.id)

/** A new chat starts from scratch, so nothing of the previous one stays on screen. */
export function ConversationPage() {
  const { conversationId } = useParams()
  return <Chat key={conversationId} id={conversationId!} />
}

function Chat({ id }: { id: string }) {
  const { t, i18n } = useTranslation()
  const errorMessage = useErrorMessage()
  const base = `/api/v1/conversations/${id}`
  const [details, setDetails] = useState<ConversationDetails | null>(null)
  const [messages, setMessages] = useState<Message[] | null>(null)
  const [hasOlder, setHasOlder] = useState(false)
  const [text, setText] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [sending, setSending] = useState(false)
  const list = useRef<HTMLOListElement>(null)
  /** The newest message shown; asking for newer ones starts here. */
  const newest = useRef<number | null>(null)

  // Again now and then, because a booking's status can change while the chat is open.
  const loadDetails = useCallback(() => {
    apiGet<ConversationDetails>(base).then(setDetails).catch((e) => setError(errorMessage(e)))
  }, [base, errorMessage])
  usePolling(loadDetails, 20)

  const refresh = useCallback(async () => {
    const after = newest.current
    try {
      const more = await apiGet<Message[]>(`${base}/messages${after === null ? '' : `?after=${after}`}`)
      if (after === null) setHasOlder(more.length === PAGE)
      setMessages((old) => merge(old ?? [], more))
      const last = more.at(-1)
      if (last) {
        newest.current = Math.max(newest.current ?? 0, last.id)
        if (more.some((m) => !m.mine)) {
          await apiPost(`${base}/read?upTo=${last.id}`)
          window.dispatchEvent(new Event(READ_EVENT))
          if (after !== null) loadDetails()
        }
      }
    } catch (e) {
      if (after === null) setError(errorMessage(e))
      // Later failures are tried again in a few seconds.
    }
  }, [base, errorMessage, loadDetails])
  usePolling(refresh, 4)

  const lastId = messages?.at(-1)?.id
  useLayoutEffect(() => {
    if (lastId) list.current?.scrollTo({ top: list.current.scrollHeight })
  }, [lastId])

  async function loadOlder() {
    try {
      const older = await apiGet<Message[]>(`${base}/messages?before=${messages![0].id}`)
      setHasOlder(older.length === PAGE)
      setMessages((old) => merge(older, old ?? []))
    } catch (e) {
      setError(errorMessage(e))
    }
  }

  async function send(event?: FormEvent) {
    event?.preventDefault()
    if (!text.trim() || sending) return
    setSending(true)
    setError(null)
    try {
      await apiPost<Message>(`${base}/messages`, { text })
      setText('')
      await refresh()
    } catch (e) {
      setError(errorMessage(e))
    } finally {
      setSending(false)
    }
  }

  const onKeyDown = (event: KeyboardEvent) => {
    if (event.key === 'Enter' && !event.shiftKey && !event.nativeEvent.isComposing) {
      event.preventDefault()
      void send()
    }
  }

  const chat = details?.conversation
  return (
    <section className="chat">
      <p><Link to="/messages">← {t('nav.messages')}</Link></p>
      {chat && (
        <>
          <h1>{chat.otherName}</h1>
          <p className="muted"><Link to={`/listings/${chat.propertyId}`}>{chat.propertyTitle}</Link></p>
          {details.bookings.map((b) => (
            <p key={b.id}>
              <BookingBadge status={b.status} />{' '}
              <Link to={chat.mySide === 'GUEST' ? `/bookings/${b.id}` : '/host/bookings'}>
                {formatDay(b.checkIn, i18n.language)} – {formatDay(b.checkOut, i18n.language)}
              </Link>
            </p>
          ))}
        </>
      )}
      {messages && (
        <>
          <ol className="messages" ref={list} aria-live="polite" tabIndex={0} aria-label={t('nav.messages')}>
            {hasOlder && <li className="older"><button type="button" className="link" onClick={() => void loadOlder()}>{t('messages.older')}</button></li>}
            {messages.length === 0 && <li className="muted">{t('messages.empty')}</li>}
            {messages.map((m) => (
              <li key={m.id} className={m.mine ? 'mine' : 'theirs'}>
                <p className="pre">{m.text}</p>
                <span className="hint">{formatMoment(m.sentAt, i18n.language)}</span>
              </li>
            ))}
          </ol>
          <form className="form chat-form" onSubmit={(e) => void send(e)}>
            <textarea
              aria-label={t('messages.write')}
              placeholder={t('messages.write')}
              rows={2}
              maxLength={2000}
              enterKeyHint="send"
              value={text}
              onChange={(e) => setText(e.target.value)}
              onKeyDown={onKeyDown}
            />
            <button type="submit" disabled={sending || !text.trim()}>{t('messages.send')}</button>
          </form>
        </>
      )}
      {error && <p className="error" role="alert">{error}</p>}
    </section>
  )
}
