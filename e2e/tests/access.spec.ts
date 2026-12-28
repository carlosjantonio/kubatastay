import { Api, refusal } from '../support/api.ts'
import { monday, today } from '../support/dates.ts'
import { API } from '../support/env.ts'
import { expect, test } from '../support/test.ts'
import { t } from '../support/text.ts'
import { newBooking, newDetails, newGuest, newListing, newOwner, sendDocuments } from '../support/world.ts'

const NOBODY = '00000000-0000-0000-0000-000000000000'

const SIGNED_IN = ['/api/v1/me', '/api/v1/bookings', '/api/v1/conversations', '/api/v1/conversations/unread', '/api/v1/reviews']
const OWNERS = ['/api/v1/host/properties', '/api/v1/host/bookings', '/api/v1/host/subscription', '/api/v1/host/verification', '/api/v1/host/reviews']
const ADMINS = [
  '/api/v1/admin/overview', '/api/v1/admin/properties?status=PENDING_REVIEW', '/api/v1/admin/verifications', '/api/v1/admin/disputes?open=true',
  '/api/v1/admin/bookings', '/api/v1/admin/owners', '/api/v1/admin/mail-settings', `/api/v1/admin/verifications/${NOBODY}/documents/ID`,
]

test('the service answers and is healthy', async () => {
  expect((await fetch(`${API}/api/v1/public/ping`)).status).toBe(200)
  expect(await (await fetch(`${API}/actuator/health`)).json()).toMatchObject({ status: 'UP' })
})

test('without signing in, private data is refused', async () => {
  for (const path of [...SIGNED_IN, ...OWNERS, ...ADMINS]) expect(await refusal(new Api().get(path)), path).toMatch(/^401/)
  expect(await refusal(new Api('not.a.token').get('/api/v1/me'))).toMatch(/^401/)
})

test('a guest cannot use the owner or admin areas', async () => {
  const guest = await newGuest({ phoneVerified: false })
  for (const path of SIGNED_IN) expect(await refusal(guest.api.get(path)), path).toBe('accepted')
  for (const path of [...OWNERS, ...ADMINS]) expect(await refusal(guest.api.get(path)), path).toMatch(/^403/)
})

test('an owner cannot use the admin area, not even for their own listing', async () => {
  const listing = await newListing({ until: 'PENDING_REVIEW' })
  for (const path of OWNERS) expect(await refusal(listing.owner.api.get(path)), path).toBe('accepted')
  for (const path of ADMINS) expect(await refusal(listing.owner.api.get(path)), path).toMatch(/^403/)
  expect(await refusal(listing.owner.api.post(`/api/v1/admin/properties/${listing.id}/approve`))).toMatch(/^403/)
})

test('nobody can sign up as an admin', async () => {
  expect(await refusal(new Api().post('/api/v1/auth/register', { ...newDetails(), accountType: 'ADMIN' }))).toBe('400 auth.accountType.invalid')
})

test('an owner cannot see or change what belongs to another owner', async () => {
  const listing = await newListing()
  const booking = await newBooking(await newGuest(), listing, { checkIn: monday() })
  const other = await newOwner({ name: 'Paulo', documents: false })
  const path = `/api/v1/host/properties/${listing.id}`
  const attempts: [string, () => Promise<unknown>][] = [
    ['read', () => other.api.get(path)],
    ['submit', () => other.api.post(`${path}/submit`)],
    ['delete', () => other.api.delete(path)],
    ['read the calendar', () => other.api.get(`${path}/calendar?from=${today()}&to=${today()}`)],
    ['change prices', () => other.api.put(`${path}/pricing`, { roomTypeId: listing.roomTypeId, basePrice: 1, weekendPrice: null, minStay: 1, cleaningFee: 0 })],
    ['confirm', () => other.api.post(`/api/v1/host/bookings/${booking}/confirm`)],
    ['decline', () => other.api.post(`/api/v1/host/bookings/${booking}/decline`, { reason: '' })],
  ]
  for (const [what, attempt] of attempts) expect(await refusal(attempt()), what).toMatch(/^404/)
})

test('a guest cannot see or touch the booking and chat of another guest', async () => {
  const listing = await newListing()
  const guest = await newGuest()
  const booking = await newBooking(guest, listing, { checkIn: monday() })
  const { conversation } = await guest.api.post('/api/v1/conversations', { bookingId: booking })
  const other = await newGuest({ name: 'Rui' })
  const attempts: [string, () => Promise<unknown>][] = [
    ['read', () => other.api.get(`/api/v1/bookings/${booking}`)],
    ['cancel', () => other.api.post(`/api/v1/bookings/${booking}/cancel`, { reason: '' })],
    ['report a problem', () => other.api.post(`/api/v1/bookings/${booking}/dispute`, { category: 'OTHER', description: 'x' })],
    ['open the chat', () => other.api.post('/api/v1/conversations', { bookingId: booking })],
    ['read messages', () => other.api.get(`/api/v1/conversations/${conversation.id}/messages`)],
    ['write a message', () => other.api.post(`/api/v1/conversations/${conversation.id}/messages`, { text: 'Olá' })],
  ]
  for (const [what, attempt] of attempts) expect(await refusal(attempt()), what).toMatch(/^404/)
})

test("an owner's identity documents are only open to admins", async () => {
  const owner = await newOwner({ documents: false })
  await sendDocuments(owner)
  const path = `/api/v1/admin/verifications/${owner.id}/documents/ID`
  expect(await refusal(owner.api.get(path))).toMatch(/^403/)
  expect(await refusal(new Api().get(path))).toMatch(/^401/)
})

test('pages for another role send people home, and private pages ask to log in', async ({ page, as }) => {
  const guest = await as(await newGuest())
  for (const path of ['/host', '/host/bookings', '/host/properties/new', '/admin', '/admin/owners']) {
    await guest.goto(path)
    await expect(guest, path).toHaveURL('/')
  }
  for (const path of ['/bookings', '/messages', '/account', '/host', '/admin']) {
    await page.goto(path)
    await expect(page.getByRole('heading', { name: t('auth.title') }), path).toBeVisible()
  }
})
