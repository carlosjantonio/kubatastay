export type PropertyType = 'HOTEL' | 'GUESTHOUSE' | 'HOME'
export type ListingStatus = 'DRAFT' | 'PENDING_REVIEW' | 'APPROVED' | 'REJECTED' | 'PAUSED'
export type CancellationPolicy = 'FLEXIBLE' | 'MODERATE' | 'STRICT'

export const AMENITIES = [
  'WIFI', 'AIR_CONDITIONING', 'PARKING', 'POOL', 'KITCHEN', 'TV', 'HOT_WATER', 'GENERATOR', 'WATER_TANK',
  'SECURITY_24H', 'BREAKFAST', 'RESTAURANT', 'WASHING_MACHINE', 'WORKSPACE', 'SEA_VIEW', 'PETS_ALLOWED',
  'WHEELCHAIR_ACCESS',
] as const
export type Amenity = (typeof AMENITIES)[number]

export interface RoomType {
  id: string
  name: string
  description: string
  capacity: number
  beds: string
  unitCount: number
}

export interface Photo {
  id: string
  url: string
  position: number
}

export interface PropertyInput {
  type: PropertyType
  title: string
  description: string
  houseRules: string
  province: string
  city: string
  neighbourhood: string
  address: string
  latitude: number | null
  longitude: number | null
  checkInFrom: string | null
  checkOutUntil: string | null
  cancellationPolicy: CancellationPolicy
  maxGuests: number | null
  bedrooms: number | null
  bathrooms: number | null
  amenities: Amenity[]
  /** Number behind "Book on WhatsApp"; empty or null hides the button. */
  whatsapp: string | null
}

export interface Property extends PropertyInput {
  id: string
  ownerId: string
  status: ListingStatus
  roomTypes: RoomType[]
  photos: Photo[]
  missingForReview: string[]
  rejectionReason: string | null
  /** Why an admin took it offline for now. */
  pauseReason: string | null
  submittedAt: string | null
  createdAt: string
}

export interface PublicProperty {
  id: string
  type: PropertyType
  title: string
  description: string
  houseRules: string
  province: string
  city: string
  neighbourhood: string | null
  approxLatitude: number | null
  approxLongitude: number | null
  checkInFrom: string | null
  checkOutUntil: string | null
  cancellationPolicy: CancellationPolicy
  maxGuests: number | null
  bedrooms: number | null
  bathrooms: number | null
  amenities: Amenity[]
  roomTypes: RoomType[]
  photos: Photo[]
  whatsapp: string | null
}

export type RoomTypeInput = Omit<RoomType, 'id'>
