import { addDays, monday, today } from '../support/dates.ts'
import { card, expect, pickStay, test } from '../support/test.ts'
import { kz, t } from '../support/text.ts'
import { newBooking, newGuest, newListing } from '../support/world.ts'
import type { Page } from '@playwright/test'

const fits = async (page: Page) =>
  expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth), `${page.url()} is wider than the screen`).toBeLessThanOrEqual(0)

test('on a phone, the menu opens and closes again on the next page', async ({ as }) => {
  const page = await as(await newGuest())
  await page.goto('/account')
  const menu = page.getByRole('button', { name: t('nav.menu') })
  const trips = page.getByRole('link', { name: t('nav.trips') })
  await expect(trips).toBeHidden()
  await menu.click()
  await trips.click()
  await expect(page.getByRole('heading', { name: t('booking.mine') })).toBeVisible()
  await expect(menu).toHaveAttribute('aria-expanded', 'false')
  await expect(trips).toBeHidden()
})

test('on a phone, a guest books a stay', async ({ as }) => {
  const listing = await newListing()
  const page = await as(await newGuest())
  await page.goto(`/listings/${listing.id}`)
  const bar = page.locator('.stay-bar')
  await bar.getByRole('link', { name: t('stay.pickDates') }).click()
  await pickStay(page, monday(), addDays(monday(), 2))
  await expect(bar).toContainText(kz(40000))
  await page.getByRole('button', { name: t('booking.request') }).click()
  await expect(page.getByText(t('booking.status.REQUESTED'), { exact: true })).toBeVisible()
})

test('no page is wider than a phone', async ({ page, as }) => {
  const listing = await newListing()
  const guest = await newGuest()
  const booking = await newBooking(guest, listing, { checkIn: today(), until: 'CONFIRMED' })
  for (const path of ['/', '/login', '/register', `/listings/${listing.id}`]) {
    await page.goto(path)
    await expect(page.getByRole('heading').first()).toBeVisible()
    await fits(page)
  }
  const traveller = await as(guest)
  for (const path of ['/bookings', `/bookings/${booking}`, '/messages', '/account']) {
    await traveller.goto(path)
    await expect(traveller.getByRole('heading').first()).toBeVisible()
    await fits(traveller)
  }
  const owner = await as(listing.owner)
  for (const path of ['/host', '/host/bookings', `/host/properties/${listing.id}`, `/host/properties/${listing.id}/calendar`]) {
    await owner.goto(path)
    await expect(owner.getByText(path === '/host/bookings' ? guest.name : listing.title).first()).toBeVisible()
    await fits(owner)
  }
  const admin = await as('admin')
  for (const path of ['/admin', '/admin/verifications', '/admin/disputes', '/admin/bookings', '/admin/owners', '/admin/email']) {
    await admin.goto(path)
    await expect(admin.getByRole('heading', { name: t('admin.title') })).toBeVisible()
    await admin.waitForLoadState('networkidle')
    await fits(admin)
  }
  await admin.goto('/admin/bookings')
  await expect(card(admin, listing.title)).toBeVisible()
})
