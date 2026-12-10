import L from 'leaflet'
import 'leaflet/dist/leaflet.css'
import { useEffect, useRef } from 'react'
import { useTranslation } from 'react-i18next'
import { useNavigate } from 'react-router'
import { formatKz } from '../calendar/money'
import type { SearchResult } from './types'

const ANGOLA: L.LatLngTuple = [-12.3, 17.5]

interface Props {
  results: SearchResult[]
  linkTo: (result: SearchResult) => string
}

export default function ResultsMap({ results, linkTo }: Props) {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const element = useRef<HTMLDivElement>(null)
  const map = useRef<L.Map | null>(null)
  const pins = useRef<L.LayerGroup | null>(null)
  const placed = results.filter((r) => r.approxLatitude !== null && r.approxLongitude !== null)

  useEffect(() => {
    const created = L.map(element.current!, { maxZoom: 16 }).setView(ANGOLA, 5)
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
    }).addTo(created)
    map.current = created
    pins.current = L.layerGroup().addTo(created)
    return () => { created.remove() }
  }, [])

  useEffect(() => {
    pins.current!.clearLayers()
    for (const r of placed) {
      const price = r.nightlyPrice === null ? t('search.noPrice') : formatKz(r.nightlyPrice)
      // Built as elements, not HTML text: titles are written by owners.
      const label = document.createElement('span')
      label.textContent = price
      const tip = document.createElement('div')
      const title = document.createElement('strong')
      title.textContent = r.title
      tip.append(title, document.createElement('br'), [r.neighbourhood, r.city].filter(Boolean).join(', '))
      L.marker([r.approxLatitude!, r.approxLongitude!], {
        icon: L.divIcon({ className: 'price-pin', html: label, iconSize: undefined }),
        title: `${r.title}, ${price}`,
        alt: `${r.title}, ${price}`,
        riseOnHover: true,
      })
        .bindTooltip(tip, { direction: 'top', offset: [0, -14] })
        .on('click', () => void navigate(linkTo(r)))
        .addTo(pins.current!)
    }
    if (placed.length > 0) {
      map.current!.fitBounds(L.latLngBounds(placed.map((r) => [r.approxLatitude!, r.approxLongitude!])), { padding: [60, 60], maxZoom: 13 })
    }
    // New results or language redraw the pins; placed, linkTo and navigate follow from them.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [results, t])

  return (
    <>
      <div ref={element} className="map" />
      <p className="hint">
        {t('search.approx')}{' '}
        {results.length > placed.length && t('search.notOnMap', { count: results.length - placed.length })}
      </p>
    </>
  )
}
