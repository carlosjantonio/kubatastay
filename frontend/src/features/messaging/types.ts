import type { BookingStatus } from '../booking/types'

export interface Conversation {
  id: string
  propertyId: string
  propertyTitle: string
  photoUrl: string | null
  mySide: 'GUEST' | 'HOST'
  otherName: string
  lastMessage: string | null
  lastMessageAt: string | null
  unread: number
}

export interface ConversationDetails {
  conversation: Conversation
  bookings: { id: string; status: BookingStatus; checkIn: string; checkOut: string }[]
}

export interface Message {
  id: number
  mine: boolean
  text: string
  sentAt: string
}
