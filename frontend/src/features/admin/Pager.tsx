import { useTranslation } from 'react-i18next'
import type { Page } from './types'

export function Pager({ page, onChange }: { page: Page<unknown>; onChange: (page: number) => void }) {
  const { t } = useTranslation()
  const pages = Math.ceil(page.total / page.size)
  if (pages < 2) return null
  return (
    <nav className="row-between">
      <button type="button" className="link" disabled={page.page === 0} onClick={() => onChange(page.page - 1)}>← {t('search.previous')}</button>
      <span>{t('search.page', { page: page.page + 1, pages })}</span>
      <button type="button" className="link" disabled={page.page + 1 >= pages} onClick={() => onChange(page.page + 1)}>{t('search.next')} →</button>
    </nav>
  )
}
