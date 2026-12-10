import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { apiGet } from '../../shared/api/client'
import { useErrorMessage } from '../auth/useErrorMessage'
import { ReviewItem } from './ReviewItem'
import { AverageRating } from './Stars'
import type { ReviewPage } from './types'

/**
 * The published reviews at this address, newest first, a page at a time. Give it a key when the address can change.
 * Leave out `none` where the average is already shown next to the list.
 */
export function ReviewList({ path, none }: { path: string; none?: string }) {
  const { t } = useTranslation()
  const errorMessage = useErrorMessage()
  const [pages, setPages] = useState<ReviewPage[]>([])
  const [next, setNext] = useState(0)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let current = true
    apiGet<ReviewPage>(`${path}?page=${next}`)
      .then((page) => { if (current) { setPages((old) => [...old.slice(0, next), page]); setError(null) } })
      .catch((e) => { if (current) setError(errorMessage(e)) })
    return () => { current = false }
  }, [path, next, errorMessage])

  const rating = pages[0]?.rating
  // Someone can publish a review between two pages, which moves the rest down by one
  const reviews = [...new Map(pages.flatMap((p) => p.reviews).map((r) => [r.id, r])).values()]
  return (
    <>
      {error && <p className="error" role="alert">{error}</p>}
      {none && rating?.count === 0 && <p className="muted">{none}</p>}
      {none && rating && <p><AverageRating {...rating} /></p>}
      <ul className="reviews">{reviews.map((r) => <li key={r.id}><ReviewItem review={r} /></li>)}</ul>
      {rating && pages.length * pages[0].size < rating.count && (
        <button type="button" className="link" onClick={() => setNext(pages.length)}>{t('review.more')}</button>
      )}
    </>
  )
}
