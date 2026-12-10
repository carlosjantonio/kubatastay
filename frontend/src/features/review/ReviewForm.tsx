import { useId, useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'

interface Props {
  title: string
  hint: string
  busy: boolean
  onSubmit: (rating: number, text: string) => void
}

/** Stars are radio buttons, so they work with the keyboard and screen readers. */
export function ReviewForm({ title, hint, busy, onSubmit }: Props) {
  const { t } = useTranslation()
  const name = useId()
  const [rating, setRating] = useState(0)
  const [text, setText] = useState('')

  const submit = (event: FormEvent) => {
    event.preventDefault()
    onSubmit(rating, text)
  }
  return (
    <form className="form review-form" onSubmit={submit}>
      <fieldset>
        <legend>{title}</legend>
        <div className="star-input">
          {[1, 2, 3, 4, 5].map((n) => (
            <label key={n} className={n <= rating ? 'on' : undefined} title={t('review.stars', { count: n })}>
              <input type="radio" name={name} value={n} required checked={rating === n} aria-label={t('review.stars', { count: n })} onChange={() => setRating(n)} />
              ★
            </label>
          ))}
        </div>
      </fieldset>
      <label>
        {t('review.text')}
        <textarea rows={3} maxLength={2000} required value={text} onChange={(e) => setText(e.target.value)} />
        <span className="hint">{hint}</span>
      </label>
      <button type="submit" disabled={busy || !rating || !text.trim()}>{t('review.send')}</button>
    </form>
  )
}
