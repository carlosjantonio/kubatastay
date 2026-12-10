export interface Pricing {
  basePrice: number
  weekendPrice: number | null
  minStay: number
  cleaningFee: number
}

/** A unit is a room type, or the whole home when roomTypeId is null. */
export interface OwnerCalendar {
  today: string
  units: {
    roomTypeId: string | null
    name: string
    unitCount: number
    pricing: Pricing | null
    nights: { date: string; price: number | null; availableUnits: number; bookedUnits: number; changed: boolean }[]
  }[]
}

export interface PublicCalendar {
  today: string
  units: {
    roomTypeId: string | null
    name: string
    pricing: Pricing | null
    nights: { date: string; price: number | null; available: boolean }[]
  }[]
}

export interface Quote {
  available: boolean
  reason: 'NO_PRICE' | 'NOT_AVAILABLE' | 'MIN_STAY' | 'TOO_MANY_GUESTS' | null
  minStay: number
  nights: { date: string; price: number | null }[]
  subtotal: number | null
  cleaningFee: number
  total: number | null
}
