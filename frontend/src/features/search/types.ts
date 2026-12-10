import type { PropertyType } from '../listing/types'

export interface SearchResult {
  id: string
  type: PropertyType
  title: string
  neighbourhood: string | null
  city: string
  province: string
  approxLatitude: number | null
  approxLongitude: number | null
  photoUrl: string | null
  roomTypeId: string | null
  roomName: string | null
  /** How many of the room type the guests need; nightlyPrice is for all of them. */
  rooms: number
  nightlyPrice: number | null
  stayTotal: number | null
  /** Null without reviews. */
  rating: number | null
  reviewCount: number
}

export interface SearchResponse {
  total: number
  page: number
  size: number
  results: SearchResult[]
}
