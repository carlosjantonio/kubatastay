import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useParams } from 'react-router'
import { apiGet, apiUrl } from '../../shared/api/client'
import { MessageButton } from '../messaging/MessageButton'
import { ReviewList } from '../review/ReviewList'
import { StayPicker } from './StayPicker'
import type { PublicProperty } from './types'

export function ListingPage() {
  const { listingId } = useParams()
  const { t } = useTranslation()
  const [listing, setListing] = useState<PublicProperty | null>(null)
  const [notFound, setNotFound] = useState(false)

  useEffect(() => {
    apiGet<PublicProperty>(`/api/v1/public/properties/${listingId}`)
      .then(setListing)
      .catch(() => setNotFound(true))
  }, [listingId])

  if (notFound) return <p>{t('listing.notFound')}</p>
  if (!listing) return null

  const place = [listing.neighbourhood, listing.city, listing.province].filter(Boolean).join(', ')
  return (
    <article className="listing">
      <h1>{listing.title}</h1>
      <p className="muted">{t(`listing.types.${listing.type}`)} · {place}</p>
      <div className="gallery">
        {listing.photos.map((photo) => (
          <img key={photo.id} src={apiUrl(photo.url)} alt="" loading="lazy" />
        ))}
      </div>
      <p className="pre">{listing.description}</p>

      {listing.type === 'HOME' ? (
        <p>
          {t('listing.homeSummary', {
            guests: listing.maxGuests,
            bedrooms: listing.bedrooms ?? 0,
            bathrooms: listing.bathrooms ?? 0,
          })}
        </p>
      ) : (
        <section>
          <h2>{t('listing.rooms')}</h2>
          <ul className="rooms">
            {listing.roomTypes.map((room) => (
              <li key={room.id}>
                <strong>{room.name}</strong> · {t('listing.upTo', { count: room.capacity })}
                {room.beds && <> · {room.beds}</>}
                {room.description && <p className="muted">{room.description}</p>}
              </li>
            ))}
          </ul>
        </section>
      )}

      <StayPicker listing={listing} />

      <section>
        <h2>{t('messages.questions')}</h2>
        <MessageButton about={{ propertyId: listing.id }} label={t('messages.toOwner')} />
      </section>

      <section>
        <h2>{t('review.title')}</h2>
        <ReviewList key={listing.id} path={`/api/v1/public/properties/${listing.id}/reviews`} none={t('review.none')} />
      </section>

      {listing.amenities.length > 0 && (
        <section>
          <h2>{t('listing.amenitiesTitle')}</h2>
          <ul className="chips">
            {listing.amenities.map((a) => <li key={a}>{t(`listing.amenities.${a}`)}</li>)}
          </ul>
        </section>
      )}

      <section>
        <h2>{t('listing.rulesTitle')}</h2>
        {(listing.checkInFrom || listing.checkOutUntil) && (
          <p>
            {listing.checkInFrom && t('listing.checkIn', { time: listing.checkInFrom.slice(0, 5) })}{' '}
            {listing.checkOutUntil && t('listing.checkOut', { time: listing.checkOutUntil.slice(0, 5) })}
          </p>
        )}
        {listing.houseRules && <p className="pre">{listing.houseRules}</p>}
        <p>{t(`listing.policies.${listing.cancellationPolicy}`)}</p>
        <p className="muted">{t('listing.payOnArrival')}</p>
      </section>
    </article>
  )
}
