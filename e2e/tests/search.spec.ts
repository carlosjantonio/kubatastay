import { Api, refusal } from '../support/api.ts'
import { addDays, monday, today } from '../support/dates.ts'
import { expect, test } from '../support/test.ts'
import { kz, t } from '../support/text.ts'
import { DOUBLE, newBooking, newGuest, newListing, newOwner, unique } from '../support/world.ts'
import type { Page } from '@playwright/test'

const results = (page: Page) => page.locator('.places h3')
const count = (page: Page, n: number) => expect(page.locator('.results-head h2')).toHaveText(t('search.results', { count: n }))
const search = (page: Page) => page.getByRole('search').getByRole('button', { name: t('search.submit') })

/** A town only one test knows, so its results are its own. */
const town = () => `Vila ${unique()}`

test('searching by place ignores accents and capitals, and combines neighbourhood and city', async ({ page }) => {
  const city = town()
  const owner = await newOwner()
  const one = await newListing({ owner, details: { city, neighbourhood: 'São João' } })
  await newListing({ owner, details: { city, neighbourhood: 'Centro' } })
  await page.goto('/')
  const where = page.getByLabel(t('search.place'), { exact: true })
  await where.fill(city.toUpperCase())
  await search(page).click()
  await count(page, 2)
  await where.fill(`sao joao, ${city}`)
  await search(page).click()
  await count(page, 1)
  await expect(results(page)).toHaveText([one.title])
  await where.fill(`${city} que não existe`)
  await search(page).click()
  await expect(page.getByText(t('search.none'))).toBeVisible()

  await page.goBack()
  await expect(results(page)).toHaveText([one.title])
  await expect(where).toHaveValue(`sao joao, ${city}`)
  await results(page).getByRole('link').click()
  await expect(page.getByRole('heading', { name: one.title })).toBeVisible()
})

test('type and price filters, cheapest first, and clearing them', async ({ page }) => {
  const city = town()
  const owner = await newOwner()
  const details = { city }
  const home = await newListing({ owner, home: { basePrice: 60000 }, details })
  const room = await newListing({ owner, details })
  const cheap = await newListing({ owner, rooms: [{ ...DOUBLE, pricing: { basePrice: 9000 } }], details })
  await page.goto(`/?q=${city}`)
  await expect(results(page)).toHaveText([cheap.title, room.title, home.title])

  const type = page.getByLabel(t('search.type'), { exact: true })
  await type.selectOption(t('search.HOME'))
  await expect(results(page)).toHaveText([home.title])
  await type.selectOption(t('search.ROOM'))
  await expect(results(page)).toHaveText([cheap.title, room.title])
  await page.getByLabel(t('search.minPrice')).fill('10000')
  await page.getByLabel(t('search.minPrice')).press('Enter')
  await expect(results(page)).toHaveText([room.title])
  await page.getByLabel(t('search.maxPrice')).fill('5000')
  await page.getByLabel(t('search.maxPrice')).press('Enter')
  await expect(page.getByRole('alert')).toHaveText(t('errors.search.price.invalid'))
  await page.getByRole('button', { name: t('search.clear') }).click()
  await expect(page).toHaveURL('/')
  await expect(type).toHaveValue('')
})

test('dates and guests leave out what is taken or too small, and go along to the listing', async ({ page }) => {
  const city = town()
  const owner = await newOwner()
  const [checkIn, checkOut] = [monday(), addDays(monday(), 2)]
  const taken = await newListing({ owner, home: { basePrice: 10000 }, details: { city } })
  await newBooking(await newGuest(), taken, { checkIn, until: 'CONFIRMED' })
  const rooms = await newListing({ owner, details: { city } })
  await newListing({ owner, rooms: [{ ...DOUBLE, unitCount: 1 }], details: { city } })
  await newListing({ owner, rooms: [{ ...DOUBLE, unitCount: 5, pricing: { basePrice: 5000, minStay: 3 } }], details: { city } })

  await page.goto(`/?q=${city}`)
  await count(page, 4)
  await page.getByRole('search').getByLabel(t('search.checkIn')).fill(checkIn)
  await page.getByRole('search').getByLabel(t('search.checkOut')).fill(checkOut)
  await page.getByLabel(t('search.guests'), { exact: true }).fill('3')
  await search(page).click()
  await expect(results(page)).toHaveText([rooms.title])
  const place = page.locator('.place')
  await expect(place).toContainText(t('search.needRooms', { count: 2, room: 'Quarto Duplo' }))
  await expect(place).toContainText(t('search.total', { price: kz(80000) }))

  await results(page).getByRole('link').click()
  await expect(page.getByLabel(t('stay.guests'), { exact: true })).toHaveValue('3')
  await expect(page.getByLabel(t('stay.rooms'), { exact: true })).toHaveValue('2')
  await expect(page.locator('.quote .total')).toContainText(kz(80000))
})

test('more than one page of results', async ({ page }) => {
  const city = town()
  const owner = await newOwner()
  for (let i = 0; i < 7; i++) await Promise.all([0, 1, 2].map(() => newListing({ owner, details: { city } })))
  await page.goto(`/?q=${city}`)
  await count(page, 21)
  await expect(results(page)).toHaveCount(20)
  await expect(page.getByRole('button', { name: t('search.previous') })).toBeDisabled()
  await page.getByRole('button', { name: t('search.next') }).click()
  await expect(results(page)).toHaveCount(1)
  await expect(page.getByText(t('search.page', { page: 2, pages: 2 }))).toBeVisible()
  await expect(page.getByRole('button', { name: t('search.next') })).toBeDisabled()
  await page.getByRole('button', { name: t('search.previous') }).click()
  await expect(results(page)).toHaveCount(20)
})

test('the map shows a pin with the price and leads to the listing', async ({ page }) => {
  const city = town()
  const owner = await newOwner()
  const listing = await newListing({ owner, details: { city } })
  await newListing({ owner, details: { city, latitude: null, longitude: null } })
  await page.goto(`/?q=${city}`)
  await page.getByRole('button', { name: t('search.map') }).click()
  await expect(page).toHaveURL(/view=map/)
  const pin = page.locator('.price-pin')
  await expect(pin).toHaveText([kz(20000)])
  await expect(page.getByText(t('search.notOnMap', { count: 1 }))).toBeVisible()
  await pin.click()
  await expect(page.getByRole('heading', { name: listing.title })).toBeVisible()
  await page.goBack()
  await page.getByRole('button', { name: t('search.list') }).click()
  await expect(results(page)).toHaveCount(2)
})

test('dates that make no sense are refused', async () => {
  const search = (query: string) => refusal(new Api().get(`/api/v1/public/search?${query}`))
  expect(await search(`checkIn=${monday()}`)).toBe('400 calendar.dates.incomplete')
  expect(await search(`checkIn=${addDays(today(), -1)}&checkOut=${monday()}`)).toBe('400 calendar.past')
  expect(await search(`checkIn=${monday()}&checkOut=${monday()}`)).toBe('400 calendar.range.invalid')
  expect(await search('guests=0')).toMatch(/^400/)
  expect(await search('page=-1')).toMatch(/^400/)
  expect(await search('type=CASTLE')).toMatch(/^400/)
})
