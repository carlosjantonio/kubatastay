import type { Booking } from '../booking/types'
import type { DisputeCategory } from '../dispute/types'
import type { ListingStatus, Property } from '../listing/types'
import type { VerificationStatus } from '../verification/types'

export interface Overview {
  pendingListings: number
  pendingVerifications: number
  openDisputes: number
}

export interface Page<T> {
  /** On all pages together. */
  total: number
  page: number
  size: number
  items: T[]
}

export interface AdminListing {
  property: Property
  owner: { id: string; name: string; email: string; phone: string; verified: boolean }
}

export interface HostDocuments {
  ownerId: string
  ownerName: string
  ownerEmail: string
  ownerPhone: string
  status: VerificationStatus
  idType: 'BI' | 'PASSPORT'
  idContentType: string
  proofContentType: string
  submittedAt: string
}

export interface Dispute {
  id: string
  category: DisputeCategory
  description: string
  openedAt: string
  resolution: string | null
  resolvedAt: string | null
  bookingStatus: Booking['status']
  checkIn: string
  checkOut: string
  total: number
  propertyId: string
  propertyTitle: string
  propertyStatus: ListingStatus
  guestName: string
  guestPhone: string | null
  guestEmail: string | null
  hostName: string
  hostPhone: string
  hostEmail: string
}

export interface AdminBooking {
  id: string
  status: Booking['status']
  source: Booking['source']
  propertyId: string
  propertyTitle: string
  city: string
  checkIn: string
  checkOut: string
  rooms: number
  guests: number
  total: number
  reason: string | null
  cancelledBy: Booking['cancelledBy']
  createdAt: string
  guestName: string
  guestPhone: string | null
  guestEmail: string | null
  hostName: string
  hostPhone: string
  hostEmail: string
  disputed: boolean
}

export interface Owner {
  id: string
  name: string
  email: string
  phone: string
  joinedAt: string
  verification: VerificationStatus | null
  /** Null before the first live listing. */
  trialEndsOn: string | null
  liveListings: number
  confirmedThisMonth: number
}

export type MailSecurity = 'NONE' | 'STARTTLS' | 'SSL'

/** How the app sends email. Never the password: only whether one is saved. savedAt is null while the server's environment applies. */
export interface MailSettings {
  host: string
  port: number
  security: MailSecurity
  username: string
  passwordSet: boolean
  fromName: string
  fromAddress: string
  savedAt: string | null
}
