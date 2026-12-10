import { useTranslation } from 'react-i18next'

/** The stars of one review. */
export function Stars({ rating }: { rating: number }) {
  const { t } = useTranslation()
  return (
    <span className="stars" role="img" aria-label={t('review.stars', { count: rating })}>
      {'★'.repeat(rating)}<span className="off">{'★'.repeat(5 - rating)}</span>
    </span>
  )
}

/** An average with the number of reviews behind it; nothing without reviews. */
export function AverageRating({ average, count }: { average: number | null; count: number }) {
  const { t, i18n } = useTranslation()
  if (average === null) return null
  const number = new Intl.NumberFormat(i18n.language, { minimumFractionDigits: 1 }).format(average)
  return <span className="average"><span className="stars" aria-hidden="true">★</span> {number} ({t('review.count', { count })})</span>
}
