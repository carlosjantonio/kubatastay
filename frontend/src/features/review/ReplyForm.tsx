import { useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'

/** The owner's one public answer to a guest's review. */
export function ReplyForm({ busy, onSubmit }: { busy: boolean; onSubmit: (text: string) => void }) {
  const { t } = useTranslation()
  const [open, setOpen] = useState(false)
  const [text, setText] = useState('')

  if (!open) {
    return <div className="actions"><button type="button" className="secondary" onClick={() => setOpen(true)}>{t('review.reply')}</button></div>
  }
  const submit = (event: FormEvent) => {
    event.preventDefault()
    onSubmit(text)
  }
  return (
    <form className="form reason-form" onSubmit={submit}>
      <label>
        {t('review.yourReply')}
        <textarea rows={2} maxLength={2000} required value={text} onChange={(e) => setText(e.target.value)} autoFocus />
        <span className="hint">{t('review.replyHint')}</span>
      </label>
      <div className="actions">
        <button type="submit" disabled={busy || !text.trim()}>{t('review.sendReply')}</button>
        <button type="button" className="secondary" onClick={() => setOpen(false)}>{t('booking.back')}</button>
      </div>
    </form>
  )
}
