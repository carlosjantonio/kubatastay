import { useEffect, useState, type CSSProperties, type ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { LICENSES, PLACES } from './places'

const SECONDS = 6

/** No movement for people who turned it off, and no extra downloads for those who save data. */
const startsPlaying = () => {
  const { connection } = navigator as Navigator & { connection?: { saveData?: boolean } }
  return !window.matchMedia('(prefers-reduced-motion: reduce)').matches && !connection?.saveData
}

/** Photos of Angola behind the top of the search page. The children lie on top of them. */
export function PlacesSlideshow({ children }: { children: ReactNode }) {
  const { t } = useTranslation()
  const [index, setIndex] = useState(0)
  const [playing, setPlaying] = useState(startsPlaying)
  /** Photos are only downloaded shortly before they are shown. */
  const [wanted, setWanted] = useState<ReadonlySet<number>>(() => new Set([0]))
  const want = (i: number) => setWanted((old) => (old.has(i) ? old : new Set(old).add(i)))

  const show = (i: number) => {
    const next = (i + PLACES.length) % PLACES.length
    want(next)
    setIndex(next)
  }
  const step = (by: number) => {
    setPlaying(false)
    show(index + by)
  }

  useEffect(() => {
    if (!playing) return
    const next = (index + 1) % PLACES.length
    const timer = setTimeout(() => {
      want(next)
      setIndex(next)
    }, SECONDS * 1000)
    return () => clearTimeout(timer)
  }, [index, playing])

  const place = PLACES[index]
  return (
    <div className="hero">
      {PLACES.map((p, i) => wanted.has(i) && (
        <picture
          key={p.key}
          className={i === index ? 'slide shown' : 'slide'}
          style={{ '--fade': p.fade } as CSSProperties}
          aria-hidden={i !== index}
        >
          <source media="(max-width: 700px)" srcSet={p.phone} />
          <img
            src={p.wide}
            alt={t(`places.${p.key}.name`)}
            style={{ objectPosition: p.position }}
            fetchPriority={i === 0 ? 'high' : 'auto'}
            onLoad={() => { if (playing && i === index) want((i + 1) % PLACES.length) }}
          />
        </picture>
      ))}
      {children}
      <div className="slide-bar">
        <div className="slide-caption" aria-live={playing ? 'off' : 'polite'}>
          <strong>{t(`places.${place.key}.name`)}</strong>
          <span>
            {t(`places.${place.key}.province`)} · {t('places.photo')} <a href={place.source}>{place.by}</a>,{' '}
            <a href={LICENSES[place.license]}>{place.license}</a>
          </span>
        </div>
        <div className="slide-buttons" role="group" aria-label={t('places.title')}>
          <button type="button" aria-label={t('places.previous')} onClick={() => step(-1)}><Icon d="M15 5l-7 7 7 7" /></button>
          <button type="button" aria-label={t(playing ? 'places.pause' : 'places.play')} onClick={() => setPlaying(!playing)}>
            {playing ? <Icon d="M8 5v14M16 5v14" /> : <Icon d="M8 5l11 7-11 7z" filled />}
          </button>
          <button type="button" aria-label={t('places.next')} onClick={() => step(1)}><Icon d="M9 5l7 7-7 7" /></button>
        </div>
      </div>
    </div>
  )
}

function Icon({ d, filled }: { d: string; filled?: boolean }) {
  return (
    <svg width="20" height="20" viewBox="0 0 24 24" fill={filled ? 'currentColor' : 'none'} stroke="currentColor" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d={d} />
    </svg>
  )
}
