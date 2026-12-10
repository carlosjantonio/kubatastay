import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { apiBlob } from '../../shared/api/client'
import { useErrorMessage } from '../auth/useErrorMessage'

/** Fetches a private document only when asked to, because every look is logged. */
export function DocumentView({ path, label, pdf }: { path: string; label: string; pdf: boolean }) {
  const { t } = useTranslation()
  const errorMessage = useErrorMessage()
  const [url, setUrl] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => () => { if (url) URL.revokeObjectURL(url) }, [url])

  const open = () => {
    setError(null)
    apiBlob(path).then((blob) => setUrl(URL.createObjectURL(blob))).catch((e) => setError(errorMessage(e)))
  }
  return (
    <div className="document">
      <strong>{label}</strong>
      {!url && <button type="button" className="link" onClick={open}>{t('admin.showDocument')}</button>}
      {url && (pdf ? <a href={url} target="_blank" rel="noreferrer">{t('admin.openPdf')}</a> : <img src={url} alt={label} />)}
      {error && <p className="error" role="alert">{error}</p>}
    </div>
  )
}
