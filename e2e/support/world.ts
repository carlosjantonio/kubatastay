import { execFileSync } from 'node:child_process'
import { randomInt } from 'node:crypto'
import { readFileSync } from 'node:fs'
import { expect } from '@playwright/test'
import { Api } from './api.ts'
import { addDays } from './dates.ts'
import { ADMIN, MAILPIT, PASSWORD } from './env.ts'

// People ---------------------------------------------------------------------------------------------------------------

export interface Person {
  id: string
  name: string
  email: string
  phone: string
  api: Api
}

/** Different in every test, so tests can run at the same time on one database. */
export const unique = () => Array.from({ length: 7 }, () => String.fromCharCode(97 + randomInt(26))).join('')

export function newDetails(firstName = 'Ana') {
  const tag = unique()
  return {
    fullName: `${firstName} ${tag[0].toUpperCase()}${tag.slice(1)}`,
    email: `${firstName.toLowerCase()}.${tag}@kubata.test`,
    phone: `+2449${String(randomInt(20_000_000, 99_999_999))}`,
    password: PASSWORD,
  }
}

async function signUp(accountType: 'GUEST' | 'HOST' | 'PROPERTY_MANAGER', firstName: string, phoneVerified: boolean): Promise<Person> {
  const details = newDetails(firstName)
  const { accessToken, user } = await new Api().post('/api/v1/auth/register', { ...details, accountType })
  const api = new Api(accessToken)
  if (phoneVerified) {
    await api.post('/api/v1/me/phone/send-code')
    await api.post('/api/v1/me/phone/verify', { code: await smsCode(details.phone) })
  }
  return { id: user.id, name: details.fullName, email: details.email, phone: details.phone, api }
}

export const newGuest = ({ name = 'Ana', phoneVerified = true } = {}) => signUp('GUEST', name, phoneVerified)

/** An owner whose documents an admin has approved, unless asked otherwise. */
export async function newOwner({ name = 'Domingos', documents = true, role = 'HOST' as 'HOST' | 'PROPERTY_MANAGER' } = {}) {
  const owner = await signUp(role, name, true)
  if (documents) {
    await sendDocuments(owner)
    await (await admin()).post(`/api/v1/admin/verifications/${owner.id}/approve`)
  }
  return owner
}

export async function sendDocuments(owner: Person) {
  const form = new FormData()
  form.append('id', new Blob([PDF], { type: 'application/pdf' }), 'bi.pdf')
  form.append('proof', new Blob([PNG], { type: 'image/png' }), 'contrato.png')
  await owner.api.post('/api/v1/host/verification?idType=BI', form)
}

let adminApi: Promise<Api> | undefined
export const admin = () =>
  (adminApi ??= new Api().post('/api/v1/auth/login', { identifier: ADMIN.email, password: ADMIN.password }).then((r) => new Api(r.accessToken)))

// Files ----------------------------------------------------------------------------------------------------------------

export const PNG = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==', 'base64')
export const PDF = Buffer.from('%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n2 0 obj<</Type/Pages/Kids[]/Count 0>>endobj\ntrailer<</Root 1 0 R>>\n%%EOF')
export const photo = (name: string) => ({ name, mimeType: 'image/png', buffer: PNG })

// Listings -------------------------------------------------------------------------------------------------------------

export interface Pricing { basePrice: number; weekendPrice?: number | null; minStay?: number; cleaningFee?: number }
export interface Room { name: string; capacity: number; unitCount: number; pricing: Pricing | null }
export interface Listing {
  id: string
  title: string
  city: string
  owner: Person
  /** The first room type; null for a whole home. */
  roomTypeId: string | null
  roomTypes: { id: string; name: string }[]
}

export const DESCRIPTION = 'Casa tranquila com quintal, perto da praia e do mercado.'

export const propertyDetails = (changes: Record<string, unknown> = {}) => ({
  type: 'GUESTHOUSE', title: `Pensão ${unique()}`, description: DESCRIPTION, houseRules: 'Não fumar.',
  province: 'Benguela', city: 'Lobito', neighbourhood: 'Restinga', address: 'Rua das Acácias, n.º 12',
  latitude: -12.33512, longitude: 13.55834, checkInFrom: '14:00', checkOutUntil: '11:00', cancellationPolicy: 'MODERATE',
  maxGuests: null, bedrooms: null, bathrooms: null, amenities: ['WIFI', 'PARKING'], whatsapp: null, ...changes,
})

interface ListingOptions {
  owner?: Person
  until?: 'DRAFT' | 'PENDING_REVIEW' | 'APPROVED'
  /** Given: a guesthouse with these rooms. */
  rooms?: Room[]
  /** Given: a whole home at this price. */
  home?: Pricing
  photos?: number
  details?: Record<string, unknown>
}

export const DOUBLE: Room = { name: 'Quarto Duplo', capacity: 2, unitCount: 2, pricing: { basePrice: 20000 } }

export async function newListing({ owner, until = 'APPROVED', rooms = [DOUBLE], home, photos = 3, details = {} }: ListingOptions = {}): Promise<Listing> {
  owner ??= await newOwner()
  const input = propertyDetails({ ...(home && { type: 'HOME', maxGuests: 6, bedrooms: 3, bathrooms: 2 }), ...details })
  const { id } = await owner.api.post('/api/v1/host/properties', input)
  const path = `/api/v1/host/properties/${id}`
  const price = (roomTypeId: string | null, p: Pricing) =>
    owner.api.put(`${path}/pricing`, { roomTypeId, weekendPrice: null, minStay: 1, cleaningFee: 0, ...p })
  const roomTypes: Listing['roomTypes'] = []
  if (home) {
    await price(null, home)
  } else {
    for (const { pricing, ...room } of rooms) {
      const made = await owner.api.post(`${path}/room-types`, { ...room, description: '', beds: '1 cama de casal' })
      roomTypes.push({ id: made.id, name: room.name })
      if (pricing) await price(made.id, pricing)
    }
  }
  for (let i = 0; i < photos; i++) {
    const form = new FormData()
    form.append('file', new Blob([PNG], { type: 'image/png' }), `foto-${i}.png`)
    await owner.api.post(`${path}/photos`, form)
  }
  if (until !== 'DRAFT') await owner.api.post(`${path}/submit`)
  if (until === 'APPROVED') await (await admin()).post(`/api/v1/admin/properties/${id}/approve`)
  return { id, title: input.title as string, city: input.city as string, owner, roomTypeId: roomTypes[0]?.id ?? null, roomTypes }
}

// Bookings -------------------------------------------------------------------------------------------------------------

interface BookingOptions { checkIn: string; nights?: number; guests?: number; rooms?: number; message?: string; until?: 'REQUESTED' | 'CONFIRMED' | 'CHECKED_IN' | 'COMPLETED' }

/** A guest's request, taken as far as asked by the owner. Returns the booking's id. */
export async function newBooking(guest: Person, listing: Listing, { checkIn, nights = 2, guests = 1, rooms = 1, message = '', until = 'REQUESTED' }: BookingOptions): Promise<string> {
  const stay = { checkIn, checkOut: addDays(checkIn, nights), rooms, guests, ...(listing.roomTypeId && { roomTypeId: listing.roomTypeId }) }
  const query = new URLSearchParams(Object.entries(stay).map(([key, value]) => [key, String(value)]))
  const quote = await guest.api.get(`/api/v1/public/properties/${listing.id}/quote?${query}`)
  const { id } = await guest.api.post('/api/v1/bookings', { ...stay, propertyId: listing.id, message, expectedTotal: quote.total })
  const steps = { REQUESTED: [], CONFIRMED: ['confirm'], CHECKED_IN: ['confirm', 'check-in'], COMPLETED: ['confirm', 'check-in', 'complete'] }[until]
  for (const step of steps) await listing.owner.api.post(`/api/v1/host/bookings/${id}/${step}`)
  return id
}

// Outside world --------------------------------------------------------------------------------------------------------

/** There is no SMS provider yet: the backend writes the messages to its log. */
export async function smsCode(phone: string, after = 0): Promise<string> {
  const codes = () => {
    const log = readFileSync(`${import.meta.dirname}/../.work/backend.log`, 'utf8')
    return log.split('\n').filter((line) => line.includes(`${phone}:`)).map((line) => line.match(/(\d{6})\b(?!.*\d{6}\b)/)?.[1]).filter(Boolean) as string[]
  }
  await expect.poll(() => codes().length, { message: `an SMS to ${phone}` }).toBeGreaterThan(after)
  return codes().at(-1)!
}

/** Waits for an email to this address with this in the subject, and returns its text. */
export async function emailTo(address: string, subject: string, timeout = 10_000): Promise<string> {
  let id: string | undefined
  await expect.poll(async () => {
    const { messages } = await (await fetch(`${MAILPIT}/api/v1/search?query=${encodeURIComponent(`to:"${address}"`)}`)).json()
    const subjects = messages.map((m: { Subject: string }) => m.Subject)
    id = messages.find((m: { Subject: string }) => m.Subject.includes(subject))?.ID
    return id ? subject : subjects
  }, { message: `an email to ${address}: ${subject}`, timeout }).toBe(subject)
  return (await (await fetch(`${MAILPIT}/api/v1/message/${id}`)).json()).Text
}

/** Changes the throwaway database directly. Only to move time on: nothing else can make a request a day old. */
export function sql(statement: string) {
  execFileSync('docker', ['compose', 'exec', '-T', 'postgres', 'psql', '-U', 'kubatastay', '-v', 'ON_ERROR_STOP=1', '-c', statement], {
    cwd: `${import.meta.dirname}/..`, stdio: 'pipe',
  })
}
