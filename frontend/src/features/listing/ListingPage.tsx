import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useParams } from 'react-router'
import { apiGet, apiUrl } from '../../shared/api/client'
import { ReviewList } from '../review/ReviewList'
import { StayPicker } from './StayPicker'
import { placeName } from './placeName'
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

  const place = placeName(listing)
  return (
    <article className="listing">
      <h1>{listing.title}</h1>
      <p className="muted">{t(`listing.types.${listing.type}`)} · {place}</p>
      {listing.photos.length > 0 && (
        <div className={`gallery gallery-${Math.min(listing.photos.length, 3)}`}>
          {listing.photos.slice(0, 3).map((photo) => <img key={photo.id} src={apiUrl(photo.url)} alt="" />)}
        </div>
      )}
      {listing.photos.length > 3 && (
        <div className="thumbs">
          {listing.photos.slice(3).map((photo) => <img key={photo.id} src={apiUrl(photo.url)} alt="" loading="lazy" />)}
        </div>
      )}

      <StayPicker
        listing={listing}
        intro={
          <>
            {listing.type === 'HOME' && (
              <p>
                <strong>
                  {t('listing.homeSummary', {
                    guests: listing.maxGuests,
                    bedrooms: listing.bedrooms ?? 0,
                    bathrooms: listing.bathrooms ?? 0,
                  })}
                </strong>
              </p>
            )}
            <p className="pre">{listing.description}</p>
            {listing.type !== 'HOME' && (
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
          </>
        }
      >
        {listing.amenities.length > 0 && (
          <section>
            <h2>{t('listing.amenitiesTitle')}</h2>
            <ul className="amenity-list">
              {listing.amenities.map((a) => <li key={a}>{t(`listing.amenities.${a}`)}</li>)}
            </ul>
          </section>
        )}

        <section>
          <h2>{t('review.title')}</h2>
          <ReviewList key={listing.id} path={`/api/v1/public/properties/${listing.id}/reviews`} none={t('review.none')} />
        </section>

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
        </section>
      </StayPicker>
    </article>
  )
}
