import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { apiPost } from '../../shared/api/client'
import { useErrorMessage } from '../auth/useErrorMessage'
import { formatMoment } from '../calendar/dates'
import { ReplyForm } from './ReplyForm'
import { ReviewForm } from './ReviewForm'
import { ReviewItem } from './ReviewItem'
import type { StayReviews } from './types'

interface Props {
  stay: StayReviews
  side: 'GUEST' | 'HOST'
  /** The listing for a guest, the guest for an owner. */
  about: string
  onChange: (stay: StayReviews) => void
}

/** Everything about the reviews of one finished stay, for one of its two people. */
export function StayReview({ stay, side, about, onChange }: Props) {
  const { t, i18n } = useTranslation()
  const errorMessage = useErrorMessage()
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const until = formatMoment(stay.reviewUntil, i18n.language)

  async function run(step: () => Promise<StayReviews>) {
    setBusy(true)
    setError(null)
    try {
      onChange(await step())
    } catch (e) {
      setError(errorMessage(e))
    } finally {
      setBusy(false)
    }
  }

  const write = (rating: number, text: string) =>
    run(() => apiPost<StayReviews>(`/api/v1/${side === 'HOST' ? 'host/' : ''}bookings/${stay.bookingId}/review`, { rating, text }))
  const { theirs } = stay
  const reply = (text: string) => run(async () => {
    await apiPost(`/api/v1/host/reviews/${theirs!.id}/reply`, { text })
    return { ...stay, theirs: { ...theirs!, reply: text.trim() } }
  })

  return (
    <div className="stay-review">
      {stay.canReview && (
        <ReviewForm
          title={t(`review.ask.${side}`, { about })}
          hint={t(theirs ? 'review.hintLast' : 'review.hint', { until })}
          busy={busy}
          onSubmit={(rating, text) => void write(rating, text)}
        />
      )}
      {stay.mine && (
        <ReviewItem review={stay.mine} title={t('review.mine')}>
          {stay.removed && <p className="error">{t('review.yoursRemoved')}</p>}
          {!stay.published && !stay.removed && <p className="hint">{t('review.hidden', { until })}</p>}
        </ReviewItem>
      )}
      {theirs && (
        <ReviewItem review={theirs} title={t(`review.theirs.${side}`, { name: theirs.authorName })}>
          {side === 'HOST' && !theirs.reply && <ReplyForm busy={busy} onSubmit={(text) => void reply(text)} />}
        </ReviewItem>
      )}
      {!stay.canReview && !stay.mine && !theirs && <p className="hint">{t('review.over')}</p>}
      {error && <p className="error" role="alert">{error}</p>}
    </div>
  )
}
