import { refusal } from '../support/api.ts'
import { monday, today } from '../support/dates.ts'
import { ADMIN } from '../support/env.ts'
import { card, expect, test, withReason } from '../support/test.ts'
import { t } from '../support/text.ts'
import { emailTo, newBooking, newGuest, newListing } from '../support/world.ts'

test('a guest reports a problem, the listing is paused, and an admin settles it', async ({ as }) => {
  const listing = await newListing()
  const guest = await newGuest()
  const waiting = await newGuest({ name: 'Espera' })
  const id = await newBooking(guest, listing, { checkIn: today(), until: 'CONFIRMED' })
  await newBooking(waiting, listing, { checkIn: monday() })
  const page = await as(guest)
  await page.goto(`/bookings/${id}`)
  await page.getByRole('button', { name: t('dispute.report') }).click()
  await page.getByLabel(t('dispute.what')).selectOption('NO_ACCESS')
  await page.getByLabel(t('dispute.describe')).fill('Ninguém abre o portão.')
  await page.getByRole('button', { name: t('dispute.send'), exact: true }).click()
  await expect(page.getByText(t('dispute.waiting'))).toBeVisible()
  await expect(page.getByRole('button', { name: t('dispute.report') })).toBeHidden()
  expect(await emailTo(listing.owner.email, `${guest.name} comunicou um problema`)).toContain('Ninguém abre o portão.')
  await emailTo(ADMIN.email, `Novo problema em ${listing.title}`)
  expect(await refusal(guest.api.post(`/api/v1/bookings/${id}/dispute`, { category: 'OTHER', description: 'Outra vez' }))).toBe('409 dispute.exists')

  const admin = await as('admin')
  await admin.goto('/admin/disputes')
  const problem = card(admin, listing.title)
  for (const text of ['Ninguém abre o portão.', guest.phone, listing.owner.phone, t('dispute.categories.NO_ACCESS')]) await expect(problem).toContainText(text)
  await withReason(problem, t('admin.pause'), 'A verificar uma queixa')
  await expect(problem).toContainText(t('listing.status.PAUSED'))

  // New bookings can't be confirmed meanwhile
  const owner = await as(listing.owner)
  await owner.goto('/host/bookings')
  await card(owner, waiting.name).getByRole('button', { name: t('booking.confirm'), exact: true }).click()
  await expect(card(owner, waiting.name).getByRole('alert')).toHaveText(t('errors.booking.listingPaused'))

  await problem.getByRole('button', { name: t('admin.resume') }).click()
  await expect(problem).toContainText(t('listing.status.APPROVED'))
  await problem.getByRole('button', { name: t('admin.settle') }).click()
  await problem.getByLabel(t('dispute.outcome')).fill('O proprietário devolve uma noite.')
  await problem.getByRole('button', { name: t('admin.settle') }).click()
  await expect(problem).toBeHidden()
  await admin.getByRole('button', { name: t('admin.settled') }).click()
  await expect(problem).toContainText('O proprietário devolve uma noite.')
  for (const person of [guest, listing.owner]) {
    expect(await emailTo(person.email, `Problema resolvido: ${listing.title}`)).toContain('O proprietário devolve uma noite.')
  }
  await page.reload()
  await expect(page.getByText('O proprietário devolve uma noite.')).toBeVisible()
})

test('a problem can only be reported from the day of arrival', async ({ as }) => {
  const listing = await newListing()
  const guest = await newGuest()
  const id = await newBooking(guest, listing, { checkIn: monday(), until: 'CONFIRMED' })
  const page = await as(guest)
  await page.goto(`/bookings/${id}`)
  await expect(page.getByText(t('booking.explain.CONFIRMED'))).toBeVisible()
  await expect(page.getByRole('button', { name: t('dispute.report') })).toBeHidden()
  expect(await refusal(guest.api.post(`/api/v1/bookings/${id}/dispute`, { category: 'OTHER', description: 'x' }))).toBe('409 dispute.closed')
})
