import { lazy, Suspense, useEffect, useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useSearchParams } from 'react-router'
import { apiGet, apiUrl } from '../../shared/api/client'
import { useErrorMessage } from '../auth/useErrorMessage'
import { addDays, todayInLuanda } from '../calendar/dates'
import { formatKz } from '../calendar/money'
import { AverageRating } from '../review/Stars'
import type { SearchResponse, SearchResult } from './types'

// The map library is only downloaded when someone opens the map.
const ResultsMap = lazy(() => import('./ResultsMap'))

const FILTERS = ['q', 'checkIn', 'checkOut', 'guests', 'type', 'minPrice', 'maxPrice'] as const
type Filters = Record<(typeof FILTERS)[number], string>

const readFilters = (params: URLSearchParams) =>
  Object.fromEntries(FILTERS.map((key) => [key, params.get(key) ?? ''])) as Filters

/** The address bar holds the search, so it can be shared and the back button works. */
export function SearchPage() {
  const { t } = useTranslation()
  const errorMessage = useErrorMessage()
  const [params, setParams] = useSearchParams()
  const [response, setResponse] = useState<SearchResponse | null>(null)
  const [error, setError] = useState<string | null>(null)
  const isMap = params.get('view') === 'map'

  const query = new URLSearchParams(params)
  query.delete('view')
  const search = query.toString()

  useEffect(() => {
    let current = true
    apiGet<SearchResponse>(`/api/v1/public/search?${search}`)
      .then((r) => { if (current) { setResponse(r); setError(null) } })
      .catch((e) => { if (current) { setResponse(null); setError(errorMessage(e)) } })
    return () => { current = false }
  }, [search, errorMessage])

  const change = (changes: Record<string, string | null>) =>
    setParams((old) => {
      const next = new URLSearchParams(old)
      for (const [key, value] of Object.entries(changes)) {
        if (value) next.set(key, value)
        else next.delete(key)
      }
      return next
    })

  const filters = readFilters(params)
  const linkTo = (r: SearchResult) => {
    const stay = new URLSearchParams({ guests: filters.guests || '1', rooms: String(r.rooms) })
    if (r.roomTypeId) stay.set('roomTypeId', r.roomTypeId)
    if (filters.checkIn) stay.set('checkIn', filters.checkIn)
    if (filters.checkOut) stay.set('checkOut', filters.checkOut)
    return `/listings/${r.id}?${stay}`
  }
  const pages = response ? Math.ceil(response.total / response.size) : 0

  return (
    <section>
      <h1>{t('search.title')}</h1>
      <p>{t('app.tagline')}</p>
      <SearchForm key={FILTERS.map((k) => filters[k]).join('|')} initial={filters} onSearch={(f) => change({ ...f, page: null })} />
      {error && <p className="error" role="alert">{error}</p>}
      {response && (
        <>
          <div className="row-between">
            <p aria-live="polite"><strong>{t('search.results', { count: response.total })}</strong></p>
            <div className="view-switch" role="group" aria-label={t('search.view')}>
              <button type="button" aria-pressed={!isMap} onClick={() => change({ view: null })}>{t('search.list')}</button>
              <button type="button" aria-pressed={isMap} onClick={() => change({ view: 'map' })}>{t('search.map')}</button>
            </div>
          </div>
          {response.total === 0 && <p>{t('search.none')}</p>}
          {isMap ? (
            <Suspense fallback={<div className="map" />}>
              <ResultsMap results={response.results} linkTo={linkTo} />
            </Suspense>
          ) : (
            <ul className="cards">
              {response.results.map((r) => <ResultCard key={r.id} result={r} to={linkTo(r)} />)}
            </ul>
          )}
          {pages > 1 && (
            <nav className="row-between">
              <button type="button" className="link" disabled={response.page === 0} onClick={() => change({ page: String(response.page - 1) })}>← {t('search.previous')}</button>
              <span>{t('search.page', { page: response.page + 1, pages })}</span>
              <button type="button" className="link" disabled={response.page + 1 >= pages} onClick={() => change({ page: String(response.page + 1) })}>{t('search.next')} →</button>
            </nav>
          )}
        </>
      )}
    </section>
  )
}

function ResultCard({ result: r, to }: { result: SearchResult; to: string }) {
  const { t } = useTranslation()
  return (
    <li className="card result">
      {r.photoUrl ? <img src={apiUrl(r.photoUrl)} alt="" loading="lazy" /> : <div className="no-photo" />}
      <div>
        <Link to={to}><strong>{r.title}</strong></Link>
        <p className="muted">{t(`listing.types.${r.type}`)} · {[r.neighbourhood, r.city, r.province].filter(Boolean).join(', ')}</p>
        {r.rating !== null && <p><AverageRating average={r.rating} count={r.reviewCount} /></p>}
        {r.roomName && <p>{r.rooms > 1 ? t('search.needRooms', { count: r.rooms, room: r.roomName }) : r.roomName}</p>}
        {r.nightlyPrice === null ? <p className="muted">{t('search.noPrice')}</p> : (
          <p>
            <strong>{t(r.stayTotal === null ? 'search.from' : 'search.perNight', { price: formatKz(r.nightlyPrice) })}</strong>
            {r.stayTotal !== null && <> · {t('search.total', { price: formatKz(r.stayTotal) })}</>}
          </p>
        )}
      </div>
    </li>
  )
}

function SearchForm({ initial, onSearch }: { initial: Filters; onSearch: (filters: Filters) => void }) {
  const { t } = useTranslation()
  const [form, setForm] = useState(initial)
  const today = todayInLuanda()
  const set = (key: keyof Filters) => (event: { target: { value: string } }) =>
    setForm((f) => ({ ...f, [key]: event.target.value }))

  const submit = (event: FormEvent) => {
    event.preventDefault()
    onSearch(form)
  }

  return (
    <form onSubmit={submit} className="form search-form" role="search">
      <div className="grid-2">
        <label className="wide">
          {t('search.place')}
          <input type="search" value={form.q} onChange={set('q')} placeholder={t('search.placeholder')} maxLength={100} />
        </label>
        <label>
          {t('search.checkIn')}
          <input type="date" value={form.checkIn} min={today} onChange={set('checkIn')} required={form.checkOut !== ''} />
        </label>
        <label>
          {t('search.checkOut')}
          <input type="date" value={form.checkOut} min={addDays(form.checkIn || today, 1)} onChange={set('checkOut')} required={form.checkIn !== ''} />
        </label>
        <label>
          {t('search.guests')}
          <input type="number" min={1} max={50} value={form.guests} placeholder="1" onChange={set('guests')} />
        </label>
        <label>
          {t('search.type')}
          <select value={form.type} onChange={set('type')}>
            <option value="">{t('search.anyType')}</option>
            <option value="ROOM">{t('search.ROOM')}</option>
            <option value="HOME">{t('search.HOME')}</option>
          </select>
        </label>
        <label>
          {t('search.minPrice')}
          <input type="number" min={0} step={1} value={form.minPrice} onChange={set('minPrice')} />
        </label>
        <label>
          {t('search.maxPrice')}
          <input type="number" min={0} step={1} value={form.maxPrice} onChange={set('maxPrice')} />
        </label>
      </div>
      <button type="submit">{t('search.submit')}</button>
      {FILTERS.some((key) => initial[key]) && (
        <button type="button" className="link" onClick={() => onSearch(readFilters(new URLSearchParams()))}>{t('search.clear')}</button>
      )}
    </form>
  )
}
