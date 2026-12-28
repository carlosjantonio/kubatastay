import { addDays, monday, today } from '../support/dates.ts'
import { card, expect, siteDay, test } from '../support/test.ts'
import { kz, t } from '../support/text.ts'
import { newBooking, newGuest, newListing, newOwner, sql } from '../support/world.ts'

test('the dashboard says what to do now and counts the month', async ({ as }) => {
  const listing = await newListing({ rooms: [{ name: 'Duplo', capacity: 2, unitCount: 9, pricing: { basePrice: 10000 } }] })
  const [asks, arrives, stays, soon, far] = await Promise.all(['Pede', 'Chega', 'Fica', 'Breve', 'Longe'].map((name) => newGuest({ name })))
  await newBooking(asks, listing, { checkIn: monday() })
  await newBooking(arrives, listing, { checkIn: today(), until: 'CONFIRMED' })
  await newBooking(stays, listing, { checkIn: today(), until: 'CHECKED_IN' })
  await newBooking(soon, listing, { checkIn: addDays(today(), 3), until: 'CONFIRMED' })
  await newBooking(far, listing, { checkIn: addDays(today(), 30), until: 'CONFIRMED' })
  const page = await as(listing.owner)
  await page.goto('/host')
  await expect(page.locator('.tiles dd')).toHaveText(['1', '1', '1', '1'])
  for (const guest of [asks, arrives, soon]) await expect(card(page, guest.name)).toBeVisible()
  await expect(card(page, far.name)).toBeHidden()
  await expect(page.locator('.trial dd')).toHaveText(['1', '4', kz(80000)])

  await card(page, asks.name).getByRole('button', { name: t('booking.confirm'), exact: true }).click()
  await expect(page.locator('.tiles dd').first()).toHaveText('0')
  await expect(page.locator('.trial dd')).toHaveText(['1', '5', kz(100000)])
  await page.getByRole('link', { name: t('dashboard.all') }).click()
  await expect(card(page, far.name)).toBeVisible()
})

test('the free trial starts with the first live listing and ends', async ({ as }) => {
  const owner = await newOwner()
  const page = await as(owner)
  await page.goto('/host')
  await expect(page.getByText(t('trial.explain.NOT_STARTED'))).toBeVisible()
  await newListing({ owner })
  await page.reload()
  const trial = page.locator('.trial')
  await expect(trial).toContainText(t('trial.status.TRIAL'))
  await expect(trial).toContainText(/\d+ dias/)

  sql(`UPDATE owner_trials SET started_on = '${addDays(today(), -100)}', ends_on = '${addDays(today(), -1)}' WHERE owner_id = '${owner.id}'`)
  await page.reload()
  await expect(trial).toContainText(t('trial.explain.TRIAL_ENDED', { end: await siteDay(page, addDays(today(), -1)) }))
})
