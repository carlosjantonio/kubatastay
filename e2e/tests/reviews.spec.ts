import { refusal } from '../support/api.ts'
import { today } from '../support/dates.ts'
import { card, expect, test } from '../support/test.ts'
import { t } from '../support/text.ts'
import { newBooking, newGuest, newListing, sql } from '../support/world.ts'
import type { Locator, Page } from '@playwright/test'

async function review(scope: Locator | Page, stars: number, text: string) {
  const send = scope.getByRole('button', { name: t('review.send') })
  await expect(send).toBeDisabled()
  await scope.getByRole('radio', { name: t('review.stars', { count: stars }) }).check({ force: true })
  await scope.getByLabel(t('review.text')).fill(text)
  await send.click()
}

test('both sides review, only then it is public, and the owner answers once', async ({ as, page: visitor }) => {
  const listing = await newListing({ details: { city: 'Namibe' } })
  const guest = await newGuest()
  const id = await newBooking(guest, listing, { checkIn: today(), until: 'COMPLETED' })
  const page = await as(guest)
  await page.goto('/bookings')
  await page.getByRole('link', { name: t('review.ask.GUEST', { about: listing.title }) }).click()
  await review(page, 4, 'Limpo e sossegado.')
  await expect(page.locator('.review-item')).toContainText('Limpo e sossegado.')
  await expect(page.getByRole('button', { name: t('review.send') })).toBeHidden()
  await visitor.goto(`/listings/${listing.id}`)
  await expect(visitor.getByText(t('review.none'))).toBeVisible()

  const owner = await as(listing.owner)
  await owner.goto('/host')
  await owner.getByRole('link', { name: t('dashboard.toReview', { count: 1 }) }).click()
  const stay = card(owner, guest.name)
  await expect(stay).not.toContainText('Limpo e sossegado.')
  await review(stay, 5, 'Hóspede impecável.')
  await expect(stay).toContainText('Limpo e sossegado.')
  await stay.getByRole('button', { name: t('review.reply') }).click()
  await stay.getByLabel(t('review.yourReply')).fill('Obrigado, volte sempre!')
  await stay.getByRole('button', { name: t('review.sendReply') }).click()
  await expect(stay.locator('.reply')).toContainText('Obrigado, volte sempre!')
  await expect(stay.getByRole('button', { name: t('review.reply') })).toBeHidden()

  await visitor.reload()
  const shown = visitor.locator('.reviews li')
  await expect(shown).toContainText('Limpo e sossegado.')
  await expect(shown).toContainText('Obrigado, volte sempre!')
  await expect(shown.getByRole('img', { name: t('review.stars', { count: 4 }) })).toBeVisible()
  await expect(visitor.locator('.average')).toContainText(t('review.count', { count: 1 }))
  await page.goto(`/bookings/${id}`)
  await expect(page.locator('main')).toContainText('Hóspede impecável.')
  expect(await refusal(guest.api.post(`/api/v1/bookings/${id}/review`, { rating: 1, text: 'Outra' }))).toBe('409 review.exists')

  // The next owner this guest writes to sees how they were
  const next = await newListing({ owner: listing.owner })
  await newBooking(guest, next, { checkIn: today() })
  await owner.goto('/host/bookings')
  const request = card(owner, next.title)
  await request.getByText(t('review.guestRating')).click()
  await expect(request).toContainText('Hóspede impecável.')

  // An admin takes the review off the listing
  const admin = await as('admin')
  await admin.goto(`/listings/${listing.id}`)
  admin.once('dialog', (dialog) => dialog.accept())
  await admin.getByRole('button', { name: t('review.remove') }).click()
  await expect(admin.getByText(t('review.removed', { count: 1 }))).toBeVisible()
  await visitor.reload()
  await expect(visitor.getByText(t('review.none'))).toBeVisible()
  await expect(visitor.getByText('Limpo e sossegado.')).toBeHidden()
  await page.reload()
  await expect(page.getByText(t('review.yoursRemoved'))).toBeVisible()
})

test('after 14 days a single review appears and it is too late to write one', async ({ as, page: visitor }) => {
  const listing = await newListing()
  const guest = await newGuest()
  const id = await newBooking(guest, listing, { checkIn: today(), until: 'COMPLETED' })
  await guest.api.post(`/api/v1/bookings/${id}/review`, { rating: 3, text: 'Podia ser melhor.' })
  sql(`UPDATE bookings SET completed_at = now() - INTERVAL '15 days' WHERE id = '${id}'`)
  await visitor.goto(`/listings/${listing.id}`)
  await expect(visitor.locator('.reviews')).toContainText('Podia ser melhor.')
  expect(await refusal(listing.owner.api.post(`/api/v1/host/bookings/${id}/review`, { rating: 5, text: 'Bom' }))).toBe('409 review.tooLate')
  const owner = await as(listing.owner)
  await owner.goto('/host/bookings')
  await expect(card(owner, guest.name)).toContainText('Podia ser melhor.')
  await expect(owner.getByRole('button', { name: t('review.send') })).toBeHidden()
})

test('a stay that is not over cannot be reviewed', async () => {
  const listing = await newListing()
  const guest = await newGuest()
  const id = await newBooking(guest, listing, { checkIn: today(), until: 'CHECKED_IN' })
  expect(await refusal(guest.api.post(`/api/v1/bookings/${id}/review`, { rating: 5, text: 'Bom' }))).toMatch(/^4(04|09)/)
  await listing.owner.api.post(`/api/v1/host/bookings/${id}/complete`)
  expect(await refusal(guest.api.post(`/api/v1/bookings/${id}/review`, { rating: 6, text: 'Bom' }))).toMatch(/^400/)
})
