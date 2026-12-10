import type { CancellationPolicy, PropertyType } from '../listing/types'

export const BOOKING_STATUSES = [
  'REQUESTED', 'CONFIRMED', 'CHECKED_IN', 'COMPLETED', 'DECLINED', 'EXPIRED', 'NO_SHOW', 'CANCELLED',
] as const
export type BookingStatus = (typeof BOOKING_STATUSES)[number]

/** Ways an owner can have agreed a booking outside the app. */
export const LOGGED_SOURCES = ['WHATSAPP', 'PHONE', 'OTHER'] as const

export interface Booking {
  id: string
  status: BookingStatus
  source: 'APP' | (typeof LOGGED_SOURCES)[number]
  property: {
    id: string
    type: PropertyType
    title: string
    neighbourhood: string | null
    city: string
    province: string
    checkInFrom: string | null
    checkOutUntil: string | null
    /** Null until the booking is confirmed, like the phone numbers below. */
    address: string | null
  }
  roomTypeId: string | null
  roomName: string | null
  checkIn: string
  checkOut: string
  rooms: number
  guests: number
  total: number
  cancellationPolicy: CancellationPolicy
  message: string
  reason: string | null
  cancelledBy: 'GUEST' | 'HOST' | null
  expiresAt: string | null
  createdAt: string
  guestName: string
  guestPhone: string | null
  guestEmail: string | null
  hostName: string
  hostPhone: string | null
}
