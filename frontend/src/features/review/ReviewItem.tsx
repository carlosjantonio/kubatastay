import type { ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { formatMoment } from '../calendar/dates'
import { Stars } from './Stars'
import type { Review } from './types'

export function ReviewItem({ review, title, children }: { review: Review; title?: string; children?: ReactNode }) {
  const { t, i18n } = useTranslation()
  return (
    <div className="review-item">
      <div className="row-between">
        <span><strong>{title ?? review.authorName}</strong> <Stars rating={review.rating} /></span>
        <span className="hint">{formatMoment(review.writtenAt, i18n.language)}</span>
      </div>
      <p className="pre">{review.text}</p>
      {review.reply && <div className="reply"><strong>{t('review.ownerReply')}</strong><p className="pre">{review.reply}</p></div>}
      {children}
    </div>
  )
}
