import { useEffect, useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate, useParams } from 'react-router'
import { ApiError, apiDelete, apiGet, apiPost, apiPut, apiUrl } from '../../shared/api/client'
import { DateInput } from '../../shared/DateInput'
import { useAuth } from '../auth/AuthContext'
import { useErrorMessage } from '../auth/useErrorMessage'
import { StatusBadge } from '../listing/StatusBadge'
import {
  AMENITIES,
  type Amenity,
  type CancellationPolicy,
  type Property,
  type PropertyInput,
  type PropertyType,
  type RoomTypeInput,
} from '../listing/types'

const EMPTY: PropertyInput = {
  type: 'GUESTHOUSE',
  title: '',
  description: '',
  houseRules: '',
  province: 'Luanda',
  city: '',
  neighbourhood: '',
  address: '',
  latitude: null,
  longitude: null,
  checkInFrom: '14:00',
  checkOutUntil: '11:00',
  cancellationPolicy: 'MODERATE',
  maxGuests: null,
  bedrooms: null,
  bathrooms: null,
  amenities: [],
  whatsapp: null,
}

const toNumber = (value: string) => (value === '' ? null : Number(value))

export function PropertyEditorPage() {
  const { propertyId } = useParams()
  const isNew = !propertyId
  const { t } = useTranslation()
  const { user } = useAuth()
  const navigate = useNavigate()
  const errorMessage = useErrorMessage()
  const [form, setForm] = useState<PropertyInput>(() => ({ ...EMPTY, whatsapp: user?.phone ?? null }))
  const [property, setProperty] = useState<Property | null>(null)
  const [loadError, setLoadError] = useState<unknown>(null)
  const [error, setError] = useState<string | null>(null)
  const [missing, setMissing] = useState<string[]>([])
  const [saved, setSaved] = useState(false)
  const [busy, setBusy] = useState(false)

  /** Replaces everything in the form: only for the first load and after saving. */
  const load = (p: Property) => {
    setProperty(p)
    setForm({
      ...p,
      neighbourhood: p.neighbourhood ?? '',
      checkInFrom: p.checkInFrom?.slice(0, 5) ?? null,
      checkOutUntil: p.checkOutUntil?.slice(0, 5) ?? null,
    })
  }

  useEffect(() => {
    if (propertyId) {
      apiGet<Property>(`/api/v1/host/properties/${propertyId}`).then(load).catch(setLoadError)
    }
  }, [propertyId])

  const set = <K extends keyof PropertyInput>(key: K, value: PropertyInput[K]) => {
    setSaved(false)
    setForm((current) => ({ ...current, [key]: value }))
  }

  async function run(action: () => Promise<void>) {
    setBusy(true)
    setError(null)
    setMissing([])
    try {
      await action()
    } catch (e) {
      setError(errorMessage(e))
      if (e instanceof ApiError) setMissing(e.missing)
    } finally {
      setBusy(false)
    }
  }

  const save = (event: FormEvent) => {
    event.preventDefault()
    void run(async () => {
      if (isNew) {
        const created = await apiPost<Property>('/api/v1/host/properties', form)
        navigate(`/host/properties/${created.id}`, { replace: true })
      } else {
        load(await apiPut<Property>(`/api/v1/host/properties/${propertyId}`, form))
        setSaved(true)
      }
    })
  }

  // These leave the form alone: it may hold text that is not saved yet
  const reload = async () => setProperty(await apiGet<Property>(`/api/v1/host/properties/${propertyId}`))

  const submit = () =>
    run(async () => setProperty(await apiPost<Property>(`/api/v1/host/properties/${propertyId}/submit`)))

  const remove = () => {
    if (!window.confirm(t('host.confirmDelete'))) return
    void run(async () => {
      await apiDelete(`/api/v1/host/properties/${propertyId}`)
      navigate('/host', { replace: true })
    })
  }

  const toggleAmenity = (amenity: Amenity) =>
    set('amenities', form.amenities.includes(amenity)
      ? form.amenities.filter((a) => a !== amenity)
      : [...form.amenities, amenity])

  const isHome = form.type === 'HOME'

  return (
    <section className="editor">
      <p><Link to="/host">← {t('host.title')}</Link></p>
      <div className="row-between">
        <h1>{isNew ? t('host.newListing') : form.title}</h1>
        {property && <StatusBadge status={property.status} />}
      </div>
      {property && <p><Link to={`/host/properties/${property.id}/calendar`}>{t('calendar.open')}</Link></p>}
      {property?.status === 'REJECTED' && property.rejectionReason && (
        <p className="error">{t('host.rejectedBecause', { reason: property.rejectionReason })}</p>
      )}
      {property?.status === 'PAUSED' && <p className="error">{t('host.pausedBecause', { reason: property.pauseReason })}</p>}
      {property?.status === 'PENDING_REVIEW' && <p className="banner">{t('host.pendingNote')}</p>}

      {(isNew || property) && <form onSubmit={save} className="form">
        <fieldset disabled={!isNew}>
          <legend>{t('host.form.type')}</legend>
          {(['HOTEL', 'GUESTHOUSE', 'HOME'] as PropertyType[]).map((type) => (
            <label key={type} className="radio">
              <input type="radio" checked={form.type === type} onChange={() => set('type', type)} />
              {t(`listing.types.${type}`)}
            </label>
          ))}
        </fieldset>
        <label>
          {t('host.form.title')}
          <input value={form.title} onChange={(e) => set('title', e.target.value)} maxLength={120} required />
        </label>
        <label>
          {t('host.form.description')}
          <textarea value={form.description} onChange={(e) => set('description', e.target.value)} rows={5} maxLength={5000} />
          <span className="hint">{t('host.form.descriptionHint')}</span>
        </label>
        <div className="grid-2">
          <label>
            {t('host.form.province')}
            <input value={form.province} onChange={(e) => set('province', e.target.value)} required />
          </label>
          <label>
            {t('host.form.city')}
            <input value={form.city} onChange={(e) => set('city', e.target.value)} required />
          </label>
          <label>
            {t('host.form.neighbourhood')}
            <input value={form.neighbourhood} onChange={(e) => set('neighbourhood', e.target.value)} />
          </label>
          <label>
            {t('host.form.address')}
            <input value={form.address} onChange={(e) => set('address', e.target.value)} />
            <span className="hint">{t('host.form.addressHint')}</span>
          </label>
          <label>
            {t('host.form.latitude')}
            <input type="number" step="any" value={form.latitude ?? ''} onChange={(e) => set('latitude', toNumber(e.target.value))} />
          </label>
          <label>
            {t('host.form.longitude')}
            <input type="number" step="any" value={form.longitude ?? ''} onChange={(e) => set('longitude', toNumber(e.target.value))} />
          </label>
          <label>
            {t('host.form.checkIn')}
            <DateInput type="time" value={form.checkInFrom ?? ''} onChange={(e) => set('checkInFrom', e.target.value || null)} />
          </label>
          <label>
            {t('host.form.checkOut')}
            <DateInput type="time" value={form.checkOutUntil ?? ''} onChange={(e) => set('checkOutUntil', e.target.value || null)} />
          </label>
        </div>
        <label>
          {t('host.form.whatsapp')}
          <input type="tel" value={form.whatsapp ?? ''} onChange={(e) => set('whatsapp', e.target.value)} maxLength={30} placeholder="923 456 789" />
          <span className="hint">{t('host.form.whatsappHint')}</span>
        </label>
        {isHome && (
          <div className="grid-3">
            <label>
              {t('host.form.maxGuests')}
              <input type="number" min={1} max={50} value={form.maxGuests ?? ''} onChange={(e) => set('maxGuests', toNumber(e.target.value))} />
            </label>
            <label>
              {t('host.form.bedrooms')}
              <input type="number" min={0} max={50} value={form.bedrooms ?? ''} onChange={(e) => set('bedrooms', toNumber(e.target.value))} />
            </label>
            <label>
              {t('host.form.bathrooms')}
              <input type="number" min={0} max={50} value={form.bathrooms ?? ''} onChange={(e) => set('bathrooms', toNumber(e.target.value))} />
            </label>
          </div>
        )}
        <fieldset>
          <legend>{t('listing.amenitiesTitle')}</legend>
          <div className="amenities">
            {AMENITIES.map((a) => (
              <label key={a} className="radio">
                <input type="checkbox" checked={form.amenities.includes(a)} onChange={() => toggleAmenity(a)} />
                {t(`listing.amenities.${a}`)}
              </label>
            ))}
          </div>
        </fieldset>
        <label>
          {t('host.form.houseRules')}
          <textarea value={form.houseRules} onChange={(e) => set('houseRules', e.target.value)} rows={3} maxLength={3000} />
        </label>
        <fieldset>
          <legend>{t('host.form.cancellation')}</legend>
          {(['FLEXIBLE', 'MODERATE', 'STRICT'] as CancellationPolicy[]).map((policy) => (
            <label key={policy} className="radio">
              <input type="radio" checked={form.cancellationPolicy === policy} onChange={() => set('cancellationPolicy', policy)} />
              {t(`listing.policies.${policy}`)}
            </label>
          ))}
        </fieldset>
        <button type="submit" disabled={busy}>{isNew ? t('host.createDraft') : t('host.save')}</button>
        {saved && <p className="success">{t('host.saved')}</p>}
      </form>}

      {property && !isHome && <RoomTypes property={property} onChange={reload} run={run} />}
      {property && <Photos property={property} onChange={reload} run={run} />}

      {property && (
        <section className="form">
          {error && <p className="error" role="alert">{error}</p>}
          {missing.length > 0 && (
            <ul className="error">{missing.map((m) => <li key={m}>{t(`host.missing.${m}`)}</li>)}</ul>
          )}
          {(property.status === 'DRAFT' || property.status === 'REJECTED') && (
            <>
              <button type="button" onClick={() => void submit()} disabled={busy}>{t('host.submit')}</button>
              <button type="button" className="link danger" onClick={remove} disabled={busy}>{t('host.delete')}</button>
            </>
          )}
          {property.status === 'APPROVED' && <Link to={`/listings/${property.id}`}>{t('host.viewLive')}</Link>}
        </section>
      )}
      {loadError != null && <p className="error" role="alert">{errorMessage(loadError)}</p>}
      {!property && error && <p className="error" role="alert">{error}</p>}
    </section>
  )
}

interface SectionProps {
  property: Property
  onChange: () => Promise<void>
  run: (action: () => Promise<void>) => Promise<void>
}

const EMPTY_ROOM: RoomTypeInput = { name: '', description: '', capacity: 2, beds: '', unitCount: 1 }

function RoomTypes({ property, onChange, run }: SectionProps) {
  const { t } = useTranslation()
  const [room, setRoom] = useState<RoomTypeInput>(EMPTY_ROOM)
  const base = `/api/v1/host/properties/${property.id}/room-types`

  const add = (event: FormEvent) => {
    event.preventDefault()
    void run(async () => {
      await apiPost(base, room)
      setRoom(EMPTY_ROOM)
      await onChange()
    })
  }

  return (
    <section>
      <h2>{t('listing.rooms')}</h2>
      <ul className="rooms">
        {property.roomTypes.map((r) => (
          <li key={r.id} className="row-between">
            <span>
              <strong>{r.name}</strong> · {t('listing.upTo', { count: r.capacity })} · {t('host.rooms.count', { count: r.unitCount })}
            </span>
            <button type="button" className="link danger" onClick={() => void run(async () => { await apiDelete(`${base}/${r.id}`); await onChange() })}>
              {t('host.remove')}
            </button>
          </li>
        ))}
      </ul>
      <form onSubmit={add} className="form grid-2">
        <label>
          {t('host.rooms.name')}
          <input value={room.name} onChange={(e) => setRoom({ ...room, name: e.target.value })} placeholder={t('host.rooms.namePlaceholder')} required />
        </label>
        <label>
          {t('host.rooms.beds')}
          <input value={room.beds} onChange={(e) => setRoom({ ...room, beds: e.target.value })} />
        </label>
        <label>
          {t('host.rooms.capacity')}
          <input type="number" min={1} max={20} value={room.capacity} onChange={(e) => setRoom({ ...room, capacity: Number(e.target.value) })} required />
        </label>
        <label>
          {t('host.rooms.unitCount')}
          <input type="number" min={1} max={1000} value={room.unitCount} onChange={(e) => setRoom({ ...room, unitCount: Number(e.target.value) })} required />
        </label>
        <button type="submit">{t('host.rooms.add')}</button>
      </form>
    </section>
  )
}

function Photos({ property, onChange, run }: SectionProps) {
  const { t } = useTranslation()
  const base = `/api/v1/host/properties/${property.id}/photos`

  const upload = (files: FileList | null) => {
    if (!files) return
    void run(async () => {
      for (const file of Array.from(files)) {
        const body = new FormData()
        body.append('file', file)
        await apiPost(base, body)
      }
      await onChange()
    })
  }

  const makeCover = (photoId: string) =>
    void run(async () => {
      const order = [photoId, ...property.photos.map((p) => p.id).filter((id) => id !== photoId)]
      await apiPut(`${base}/order`, order)
      await onChange()
    })

  return (
    <section>
      <h2>{t('host.photos.title')}</h2>
      <p className="hint">{t('host.photos.hint')}</p>
      <ul className="photo-grid">
        {property.photos.map((photo, index) => (
          <li key={photo.id}>
            <img src={apiUrl(photo.url)} alt="" />
            {index === 0 ? (
              <span className="badge">{t('host.photos.cover')}</span>
            ) : (
              <button type="button" className="link" onClick={() => makeCover(photo.id)}>{t('host.photos.makeCover')}</button>
            )}
            <button type="button" className="link danger" onClick={() => void run(async () => { await apiDelete(`${base}/${photo.id}`); await onChange() })}>
              {t('host.remove')}
            </button>
          </li>
        ))}
      </ul>
      <label className="button">
        {t('host.photos.add')}
        <input type="file" accept="image/jpeg,image/png,image/webp" multiple hidden onChange={(e) => { upload(e.target.files); e.target.value = '' }} />
      </label>
    </section>
  )
}
