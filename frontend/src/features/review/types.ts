/** average has one decimal, and is null without reviews. */
export interface Rating {
  average: number | null
  count: number
}

export interface Review {
  id: string
  rating: number
  text: string
  writtenAt: string
  authorName: string
  reply: string | null
}

export interface ReviewPage {
  rating: Rating
  /** Taken down by an admin. */
  removed: number
  page: number
  size: number
  reviews: Review[]
}

/** A finished stay for one of its two people. theirs stays null until it is published. */
export interface StayReviews {
  bookingId: string
  reviewUntil: string
  canReview: boolean
  /** Whether the other side can read mine. */
  published: boolean
  /** Whether an admin took mine down. */
  removed: boolean
  mine: Review | null
  theirs: Review | null
}

export interface HostReviews {
  bookings: StayReviews[]
  /** How other owners rated the guests of bookings still ahead. */
  guests: { bookingId: string; average: number; count: number }[]
}
