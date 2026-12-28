import { refusal } from '../support/api.ts'
import { monday } from '../support/dates.ts'
import { card, expect, siteDay, test } from '../support/test.ts'
import { t } from '../support/text.ts'
import { emailTo, newBooking, newGuest, newListing } from '../support/world.ts'
import type { Page } from '@playwright/test'

/** An open chat looks for new messages every 4 seconds. */
const SOON = { timeout: 15_000 }
const write = (page: Page) => page.getByRole('textbox', { name: t('messages.write') })

test('guest and owner talk to each other without reloading', async ({ as }) => {
  const listing = await newListing()
  const guest = await newGuest()
  const page = await as(guest)
  await page.goto('/messages')
  await expect(page.getByText(t('messages.none'))).toBeVisible()
  await page.goto(`/listings/${listing.id}`)
  await page.getByRole('button', { name: t('messages.toOwner') }).click()
  await expect(page.getByRole('heading', { name: listing.owner.name })).toBeVisible()
  await expect(page.getByText(t('messages.empty'))).toBeVisible()
  const send = page.getByRole('button', { name: t('messages.send'), exact: true })
  await write(page).fill('   ')
  await expect(send).toBeDisabled()
  await write(page).fill('Bom dia!\nTem estacionamento?')
  await send.click()
  await expect(page.locator('.messages .mine')).toContainText('Tem estacionamento?')
  await expect(write(page)).toHaveValue('')

  const owner = await as(listing.owner)
  await owner.goto('/host')
  await expect(owner.getByLabel(t('messages.unread', { count: 1 }))).toBeVisible()
  await owner.getByRole('link', { name: t('nav.messages') }).click()
  await expect(card(owner, guest.name)).toContainText('Tem estacionamento?')
  await expect(owner.getByLabel(t('messages.new', { count: 1 }))).toBeVisible()
  await owner.getByRole('link', { name: guest.name }).click()
  await expect(owner.locator('.messages .theirs')).toContainText('Bom dia!')
  await expect(owner.getByLabel(t('messages.unread', { count: 1 }))).toBeHidden()
  await write(owner).fill('Sim, <b>dentro</b> do quintal.')
  await write(owner).press('Enter')
  await expect(page.locator('.messages .theirs')).toContainText('Sim, <b>dentro</b> do quintal.', SOON)
})

test('a chat opened from a booking shows that booking, for both sides', async ({ as }) => {
  const listing = await newListing()
  const guest = await newGuest()
  const id = await newBooking(guest, listing, { checkIn: monday() })
  const owner = await as(listing.owner)
  await owner.goto('/host/bookings')
  await card(owner, guest.name).getByRole('button', { name: t('messages.toGuest') }).click()
  await expect(owner.getByRole('heading', { name: guest.name })).toBeVisible()
  await expect(owner.getByText(t('booking.status.REQUESTED'), { exact: true })).toBeVisible()
  const page = await as(guest)
  await page.goto(`/bookings/${id}`)
  await page.getByRole('button', { name: t('messages.toOwner') }).click()
  await expect(page).toHaveURL(new URL(owner.url()).pathname)
  await page.getByRole('link', { name: new RegExp(await siteDay(page, monday())) }).click()
  await expect(page).toHaveURL(`/bookings/${id}`)
})

test('long chats load earlier messages when asked', async ({ as }) => {
  const listing = await newListing()
  const guest = await newGuest()
  const { conversation } = await guest.api.post('/api/v1/conversations', { propertyId: listing.id })
  for (let i = 1; i <= 55; i++) await guest.api.post(`/api/v1/conversations/${conversation.id}/messages`, { text: `Mensagem ${i}.` })
  const page = await as(listing.owner)
  await page.goto(`/messages/${conversation.id}`)
  const messages = page.locator('.messages .theirs')
  await expect(messages).toHaveCount(50)
  await expect(messages.last()).toContainText('Mensagem 55.')
  await page.getByRole('button', { name: t('messages.older') }).click()
  await expect(messages).toHaveCount(55)
  await expect(messages.first()).toContainText('Mensagem 1.')
  await expect(page.getByRole('button', { name: t('messages.older') })).toBeHidden()
})

test('an unread message is announced by email', async () => {
  test.slow() // Looked for every 30 seconds
  const listing = await newListing()
  const guest = await newGuest()
  const { conversation } = await guest.api.post('/api/v1/conversations', { propertyId: listing.id })
  await guest.api.post(`/api/v1/conversations/${conversation.id}/messages`, { text: 'Aceitam crianças?' })
  const text = await emailTo(listing.owner.email, `Nova mensagem de ${guest.name}`, 45_000)
  expect(text).toContain('Aceitam crianças?')
  expect(text).toContain(`/messages/${conversation.id}`)
})

test('writing to an owner needs an account with a confirmed phone, and nobody writes to themselves', async ({ page, as }) => {
  const listing = await newListing()
  await page.goto(`/listings/${listing.id}`)
  await expect(page.getByRole('link', { name: t('messages.loginFirst') })).toBeVisible()
  const unverified = await as(await newGuest({ phoneVerified: false }))
  await unverified.goto(`/listings/${listing.id}`)
  await expect(unverified.getByRole('link', { name: t('messages.verifyFirst') })).toBeVisible()
  const owner = await as(listing.owner)
  await owner.goto(`/listings/${listing.id}`)
  await owner.getByRole('button', { name: t('messages.toOwner') }).click()
  await expect(owner.getByRole('alert')).toHaveText(t('errors.messaging.ownListing'))

  const guest = await newGuest()
  const { conversation } = await guest.api.post('/api/v1/conversations', { propertyId: listing.id })
  expect(await refusal(guest.api.post(`/api/v1/conversations/${conversation.id}/messages`, { text: 'x'.repeat(2001) }))).toMatch(/^400/)
})
