import { addDays, monday } from '../support/dates.ts'
import { calendarDay, expect, pickStay, siteDay, test } from '../support/test.ts'
import { kz, t } from '../support/text.ts'
import { DOUBLE, newBooking, newGuest, newListing } from '../support/world.ts'

test('the total counts weekend nights, rooms and the cleaning fee', async ({ page }) => {
  const listing = await newListing({ rooms: [{ ...DOUBLE, pricing: { basePrice: 20000, weekendPrice: 26000, cleaningFee: 5000 } }] })
  const thursday = addDays(monday(), 3)
  await page.goto(`/listings/${listing.id}`)
  await pickStay(page, thursday, addDays(thursday, 3))
  const total = page.locator('.quote .total')
  await expect(total).toContainText(kz(20000 + 2 * 26000 + 5000))
  await page.getByLabel(t('stay.rooms'), { exact: true }).fill('2')
  await expect(total).toContainText(kz(2 * (20000 + 2 * 26000) + 5000))
  await expect(page.locator('.stay-dates')).toContainText(await siteDay(page, thursday))
  await page.getByRole('button', { name: t('stay.clear') }).click()
  await expect(total).toBeHidden()
})

test('the page explains why a stay is not possible', async ({ page }) => {
  const listing = await newListing({ rooms: [{ ...DOUBLE, pricing: { basePrice: 20000, minStay: 3 } }] })
  await page.goto(`/listings/${listing.id}`)
  await pickStay(page, monday(), addDays(monday(), 2))
  await expect(page.getByText(t('stay.reasons.MIN_STAY', { count: 3 }))).toBeVisible()
  await pickStay(page, monday(), addDays(monday(), 3))
  await expect(page.locator('.quote .total')).toContainText(kz(60000))
  await page.getByLabel(t('stay.guests'), { exact: true }).fill('3')
  await expect(page.getByText(t('stay.reasons.TOO_MANY_GUESTS'))).toBeVisible()
  await page.getByLabel(t('stay.rooms'), { exact: true }).fill('3')
  await expect(page.getByText(t('stay.reasons.NOT_AVAILABLE'))).toBeVisible()
  await expect(page.getByRole('link', { name: t('booking.loginFirst') })).toBeHidden()
})

test('booked nights cannot be chosen, but a stay may end on the first of them', async ({ page }) => {
  const listing = await newListing({ home: { basePrice: 50000 } })
  const start = addDays(monday(), 2)
  await newBooking(await newGuest(), listing, { checkIn: start, until: 'CONFIRMED' })
  await page.goto(`/listings/${listing.id}`)
  const taken = await calendarDay(page, start)
  await expect(taken).toBeDisabled()
  await expect(taken).toHaveAccessibleName(new RegExp(t('stay.unavailable')))
  await expect(await calendarDay(page, addDays(start, 2))).toBeEnabled()
  await pickStay(page, monday(), start)
  await expect(page.locator('.quote .total')).toContainText(kz(100000))
})

test('each room type has its own price on the listing', async ({ page }) => {
  const listing = await newListing({ rooms: [DOUBLE, { name: 'Suite', capacity: 4, unitCount: 1, pricing: { basePrice: 50000 } }] })
  await page.goto(`/listings/${listing.id}`)
  await expect(page.locator('.stay-price')).toContainText(kz(20000))
  await page.getByLabel(t('stay.room')).selectOption('Suite')
  await expect(page.locator('.stay-price')).toContainText(kz(50000))
})

test('the WhatsApp button writes the message for the guest', async ({ page }) => {
  const listing = await newListing({ details: { whatsapp: '923 456 789' } })
  await page.goto(`/listings/${listing.id}`)
  const link = page.getByRole('link', { name: t('whatsapp.button') })
  await expect(link).toHaveAttribute('href', /^https:\/\/wa\.me\/244923456789\?text=/)
  await pickStay(page, monday(), addDays(monday(), 2))
  await expect(page.locator('.quote .total')).toBeVisible()
  const message = new URL((await link.getAttribute('href'))!).searchParams.get('text')
  expect(message).toContain(t('whatsapp.hello', { title: listing.title }))
  expect(message).toContain(t('whatsapp.room', { room: '1 × Quarto Duplo' }))
  expect(message).toContain(t('whatsapp.total', { total: kz(40000) }))
  expect(message).toContain(`/listings/${listing.id}`)

  const without = await newListing({ owner: listing.owner })
  await page.goto(`/listings/${without.id}`)
  await expect(page.getByRole('heading', { name: without.title })).toBeVisible()
  await expect(link).toBeHidden()
})

test('a listing that does not exist', async ({ page }) => {
  await page.goto('/listings/00000000-0000-0000-0000-000000000000')
  await expect(page.getByText(t('listing.notFound'))).toBeVisible()
})
