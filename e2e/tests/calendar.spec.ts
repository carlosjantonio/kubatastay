import { refusal } from '../support/api.ts'
import { addDays, monday, today } from '../support/dates.ts'
import { calendarDay, expect, test } from '../support/test.ts'
import { kz, t } from '../support/text.ts'
import { DOUBLE, newListing } from '../support/world.ts'

test('an owner sets the normal prices, which guests then see', async ({ as, page: visitor }) => {
  const listing = await newListing({ rooms: [{ ...DOUBLE, pricing: null }] })
  await visitor.goto(`/listings/${listing.id}`)
  await expect(visitor.getByText(t('stay.noPrice'))).toBeVisible()

  const page = await as(listing.owner)
  await page.goto(`/host/properties/${listing.id}/calendar`)
  await expect(page.getByText(t('calendar.noPricing'))).toBeVisible()
  await page.getByLabel(t('calendar.basePrice')).fill('18000')
  await page.getByLabel(t('calendar.weekendPrice')).fill('22500')
  await page.getByLabel(t('calendar.minStay')).fill('2')
  await page.getByLabel(t('calendar.cleaningFee')).fill('3000')
  await page.getByRole('button', { name: t('calendar.savePricing') }).click()
  await expect(page.getByText(t('host.saved'), { exact: true })).toBeVisible()
  await expect(page.getByText(t('calendar.noPricing'))).toBeHidden()

  const start = monday()
  await visitor.reload()
  await expect(await calendarDay(page, start)).toHaveAccessibleName(new RegExp(kz(18000)))
  for (const [offset, price] of [[3, 18000], [4, 22500], [5, 22500], [6, 18000]]) {
    await expect(await calendarDay(visitor, addDays(start, offset)), `${offset} days after Monday`).toHaveAccessibleName(new RegExp(kz(price)))
  }
  await expect(visitor.locator('.stay-price')).toContainText(kz(18000))

  await page.reload()
  await expect(page.getByLabel(t('calendar.weekendPrice'))).toHaveValue('22500')
})

test('special prices, fewer rooms, closed nights and back to normal', async ({ as }) => {
  const listing = await newListing()
  const page = await as(listing.owner)
  await page.goto(`/host/properties/${listing.id}/calendar`)
  const [first, last] = [monday(), addDays(monday(), 2)]
  const select = async () => {
    await (await calendarDay(page, first)).click()
    await (await calendarDay(page, last)).click()
  }
  const night = await calendarDay(page, first)
  await expect(night).toHaveAccessibleName(new RegExp(t('calendar.free', { count: 2 })))

  await select()
  await expect(page.locator('.night-actions strong')).toContainText(t('stay.nights', { count: 3 }))
  await page.getByLabel(t('calendar.specialPrice')).fill('35000')
  await page.getByRole('button', { name: t('calendar.setPrice') }).click()
  await expect(night).toHaveAccessibleName(new RegExp(`${kz(35000)}.*${t('calendar.changed')}`))
  await expect(await calendarDay(page, last)).toHaveAccessibleName(new RegExp(kz(35000)))
  await expect(await calendarDay(page, addDays(last, 1))).toHaveAccessibleName(new RegExp(kz(20000)))

  await select()
  await page.getByLabel(t('calendar.units')).fill('1')
  await page.getByRole('button', { name: t('calendar.setUnits'), exact: true }).click()
  await expect(await calendarDay(page, first)).toHaveAccessibleName(new RegExp(t('calendar.free', { count: 1 })))

  await select()
  await page.getByRole('button', { name: t('calendar.close') }).click()
  await expect(await calendarDay(page, first)).toHaveAccessibleName(new RegExp(t('calendar.closed')))
  await select()
  await page.getByRole('button', { name: t('calendar.openNights') }).click()
  await expect(await calendarDay(page, first)).toHaveAccessibleName(new RegExp(t('calendar.free', { count: 2 })))

  await select()
  await page.getByRole('button', { name: t('calendar.reset') }).click()
  await expect(await calendarDay(page, first)).toHaveAccessibleName(new RegExp(kz(20000)))
  await expect(await calendarDay(page, first)).not.toHaveAccessibleName(new RegExp(t('calendar.changed')))

  await select()
  await page.getByRole('button', { name: t('calendar.clear') }).click()
  await expect(page.locator('.night-actions')).toBeHidden()
})

test('each room type has its own prices', async ({ as }) => {
  const listing = await newListing({ rooms: [DOUBLE, { name: 'Suite', capacity: 4, unitCount: 1, pricing: { basePrice: 50000 } }] })
  const page = await as(listing.owner)
  await page.goto(`/host/properties/${listing.id}/calendar`)
  const price = page.getByLabel(t('calendar.basePrice'))
  await page.getByLabel(t('calendar.room')).selectOption('Suite')
  await expect(price).toHaveValue('50000')
  await page.getByLabel(t('calendar.room')).selectOption('Quarto Duplo')
  await expect(price).toHaveValue('20000')
})

test('without room types there is nothing to price yet', async ({ as }) => {
  const listing = await newListing({ rooms: [], until: 'DRAFT' })
  const page = await as(listing.owner)
  await page.goto(`/host/properties/${listing.id}/calendar`)
  await expect(page.getByText(t('calendar.noRooms'))).toBeVisible()
})

test('changes that make no sense are refused', async () => {
  const listing = await newListing()
  const change = (values: object) => refusal(listing.owner.api.put(`/api/v1/host/properties/${listing.id}/calendar`, {
    roomTypeId: listing.roomTypeId, from: monday(), to: monday(), action: 'SET_PRICE', price: 1000, ...values,
  }))
  const read = (from: string, to: string) => refusal(listing.owner.api.get(`/api/v1/host/properties/${listing.id}/calendar?from=${from}&to=${to}`))
  expect(await change({})).toBe('accepted')
  expect(await change({ from: addDays(today(), -1) })).toBe('400 calendar.past')
  expect(await change({ to: addDays(monday(), -1) })).toBe('400 calendar.range.invalid')
  expect(await change({ from: addDays(today(), 729), to: addDays(today(), 731) })).toBe('400 calendar.tooFar')
  expect(await change({ action: 'SET_AVAILABILITY', price: null, availableUnits: 3 })).toBe('400 calendar.units.tooMany')
  expect(await change({ price: -5 })).toMatch(/^400/)
  expect(await read(today(), addDays(today(), 400))).toBe('400 calendar.range.tooLong')
})
