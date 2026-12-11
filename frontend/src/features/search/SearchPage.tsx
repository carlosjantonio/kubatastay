import { lazy, Suspense, useEffect, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useSearchParams } from 'react-router'
import { Header } from '../../app/Header'
import { apiGet, apiUrl } from '../../shared/api/client'
import { useErrorMessage } from '../auth/useErrorMessage'
import { formatKz } from '../calendar/money'
import { NoPhoto } from '../listing/NoPhoto'
import { placeName } from '../listing/placeName'
import { AverageRating } from '../review/Stars'
import { readFilters, type Filters } from './filters'
import { PlacesSlideshow } from './PlacesSlideshow'
import { ResultFilters } from './ResultFilters'
import { SearchBar } from './SearchBar'
import type { SearchResponse, SearchResult } from './types'

// The map library is only downloaded when someone opens the map.
const ResultsMap = lazy(() => import('./ResultsMap'))

/** The address bar holds the search, so it can be shared and the back button works. */
export function SearchPage() {
  const { t } = useTranslation()
  const errorMessage = useErrorMessage()
  const [params, setParams] = useSearchParams()
  const [response, setResponse] = useState<SearchResponse | null>(null)
  const [error, setError] = useState<string | null>(null)
  const isMap = params.get('view') === 'map'
  const results = useRef<HTMLElement>(null)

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
  const searchFor = (stay: Partial<Filters>) => {
    change({ ...stay, page: null })
    // The photos fill the screen, so without this nothing seems to happen
    results.current?.scrollIntoView()
  }
  const pages = response ? Math.ceil(response.total / response.size) : 0

  return (
    <>
      <PlacesSlideshow>
        <Header over />
        <div className="hero-title">
          <h1>{t('search.title')}</h1>
          <p>{t('app.tagline')}</p>
        </div>
      </PlacesSlideshow>
      <SearchBar key={[filters.q, filters.checkIn, filters.checkOut, filters.guests].join('|')} initial={filters} onSearch={searchFor} />
      <section ref={results} className="results">
        <div className="results-head">
          <h2 aria-live="polite">{response && t('search.results', { count: response.total })}</h2>
          <ResultFilters
            filters={filters}
            onChange={(changes) => change({ ...changes, page: null })}
            onClear={() => change({ ...readFilters(new URLSearchParams()), page: null })}
          />
          <div className="view-switch" role="group" aria-label={t('search.view')}>
            <button type="button" aria-pressed={!isMap} onClick={() => change({ view: null })}>{t('search.list')}</button>
            <button type="button" aria-pressed={isMap} onClick={() => change({ view: 'map' })}>{t('search.map')}</button>
          </div>
        </div>
        {error && <p className="error" role="alert">{error}</p>}
        {response && (
          <>
            {response.total === 0 && <p>{t('search.none')}</p>}
            {isMap ? (
              <Suspense fallback={<div className="map" />}>
                <ResultsMap results={response.results} linkTo={linkTo} />
              </Suspense>
            ) : (
              <ul className="places">
                {response.results.map((r) => <ResultCard key={r.id} result={r} to={linkTo(r)} />)}
              </ul>
            )}
            {pages > 1 && (
              <nav className="row-between pager">
                <button type="button" className="link" disabled={response.page === 0} onClick={() => change({ page: String(response.page - 1) })}>← {t('search.previous')}</button>
                <span>{t('search.page', { page: response.page + 1, pages })}</span>
                <button type="button" className="link" disabled={response.page + 1 >= pages} onClick={() => change({ page: String(response.page + 1) })}>{t('search.next')} →</button>
              </nav>
            )}
          </>
        )}
      </section>
    </>
  )
}

function ResultCard({ result: r, to }: { result: SearchResult; to: string }) {
  const { t } = useTranslation()
  return (
    <li className="place">
      <Link to={to} className="place-photo" tabIndex={-1} aria-hidden="true">
        {r.photoUrl ? <img src={apiUrl(r.photoUrl)} alt="" loading="lazy" /> : <NoPhoto />}
      </Link>
      <div className="place-text">
        <div>
          <h3><Link to={to}>{r.title}</Link></h3>
          <p>{t(`listing.types.${r.type}`)} · {placeName(r)}</p>
          {(r.roomName || r.rating !== null) && (
            <p>
              {r.roomName && (r.rooms > 1 ? t('search.needRooms', { count: r.rooms, room: r.roomName }) : r.roomName)}
              {r.roomName && r.rating !== null && ' · '}
              {r.rating !== null && <AverageRating average={r.rating} count={r.reviewCount} />}
            </p>
          )}
        </div>
        {r.nightlyPrice === null ? <p>{t('search.noPrice')}</p> : (
          <p className="place-price">
            {r.stayTotal === null && <>{t('price.from')} </>}
            <strong>{formatKz(r.nightlyPrice)}</strong>{' '}
            <span>{t('price.perNight')}</span>
            {r.stayTotal !== null && <span>{t('search.total', { price: formatKz(r.stayTotal) })}</span>}
          </p>
        )}
      </div>
    </li>
  )
}
