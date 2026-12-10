import { useState, type ReactNode } from 'react'
import { useTranslation } from 'react-i18next'

/** A search box with room for a filter next to it. */
export function AdminSearch({ label, onSearch, children }: { label: string; onSearch: (text: string) => void; children?: ReactNode }) {
  const { t } = useTranslation()
  const [text, setText] = useState('')
  return (
    <form className="form admin-search" onSubmit={(e) => { e.preventDefault(); onSearch(text) }}>
      <label>{label}<input type="search" maxLength={100} value={text} onChange={(e) => setText(e.target.value)} /></label>
      {children}
      <button type="submit">{t('search.submit')}</button>
    </form>
  )
}
