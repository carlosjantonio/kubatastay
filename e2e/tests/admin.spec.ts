import { refusal } from '../support/api.ts'
import { addDays, monday, today } from '../support/dates.ts'
import { ADMIN } from '../support/env.ts'
import { card, expect, siteDay, test } from '../support/test.ts'
import { kz, t } from '../support/text.ts'
import { admin as adminApi, emailTo, newBooking, newGuest, newListing, newOwner, unique } from '../support/world.ts'

const submit = { name: t('search.submit'), exact: true }

test('the tabs lead to every admin page and count what is waiting', async ({ as }) => {
  await newListing({ until: 'PENDING_REVIEW' })
  const page = await as('admin')
  await page.goto('/')
  await page.getByRole('link', { name: t('nav.admin') }).click()
  const tabs = page.locator('.tabs')
  await expect(tabs.getByRole('link', { name: t('admin.tabs.listings') }).locator('.count')).toHaveText(/^[1-9]\d*$/)
  for (const [tab, path] of Object.entries({ verifications: '/admin/verifications', disputes: '/admin/disputes', bookings: '/admin/bookings', owners: '/admin/owners', email: '/admin/email', listings: '/admin' })) {
    await tabs.getByRole('link', { name: t(`admin.tabs.${tab}`) }).click()
    await expect(page).toHaveURL(path)
    await expect(page.getByRole('alert')).toHaveCount(0)
  }
})

test('finding bookings by guest, owner or listing, and by status', async ({ as }) => {
  const listing = await newListing()
  const guest = await newGuest()
  const id = await newBooking(guest, listing, { checkIn: monday() })
  await guest.api.post(`/api/v1/bookings/${id}/cancel`, { reason: 'Doença' })
  await newBooking(guest, listing, { checkIn: monday(), until: 'CONFIRMED' })
  const page = await as('admin')
  await page.goto('/admin/bookings')
  const box = page.getByRole('searchbox')
  for (const text of [guest.name, listing.owner.name, listing.title]) {
    await box.fill(text)
    await page.getByRole('button', submit).click()
    await expect(page.getByText(t('admin.bookingCount', { count: 2 }), { exact: true })).toBeVisible()
  }
  await page.getByLabel(t('admin.status')).selectOption('CANCELLED')
  await expect(page.getByText(t('admin.bookingCount', { count: 1 }), { exact: true })).toBeVisible()
  const booking = card(page, listing.title)
  for (const text of [t('admin.cancelledBy.GUEST'), 'Doença', guest.phone, listing.owner.email, kz(40000)]) await expect(booking).toContainText(text)
  await box.fill(unique())
  await page.getByRole('button', submit).click()
  await expect(page.getByText(t('admin.bookingCount', { count: 0 }), { exact: true })).toBeVisible()
})

test('long lists come in pages', async ({ as }) => {
  const listing = await newListing()
  for (let i = 0; i < 21; i++) {
    await listing.owner.api.post(`/api/v1/host/properties/${listing.id}/bookings`, {
      roomTypeId: listing.roomTypeId, source: 'PHONE', guestName: `Cliente ${i}`, checkIn: addDays(monday(), i), checkOut: addDays(monday(), i + 1), rooms: 1, guests: 1,
    })
  }
  const page = await as('admin')
  await page.goto('/admin/bookings')
  await page.getByRole('searchbox').fill(listing.title)
  await page.getByRole('button', submit).click()
  await expect(page.locator('li.card')).toHaveCount(20)
  await page.getByRole('button', { name: t('search.next') }).click()
  await expect(page.locator('li.card')).toHaveCount(1)
  await expect(page.getByText(t('search.page', { page: 2, pages: 2 }))).toBeVisible()
})

test('finding an owner and moving the end of the free trial', async ({ as }) => {
  const { owner } = await newListing()
  const page = await as('admin')
  await page.goto('/admin/owners')
  await page.getByRole('searchbox').fill(owner.phone)
  await page.getByRole('button', submit).click()
  const found = page.locator('li.card')
  await expect(found).toHaveCount(1)
  await expect(found).toContainText(owner.name)
  await expect(found).toContainText(t('verification.status.APPROVED'))
  const end = addDays(today(), 200)
  await found.getByRole('button', { name: t('admin.changeTrial') }).click()
  await found.getByLabel(t('admin.trialEnd')).fill(end)
  await found.getByRole('button', { name: t('host.save') }).click()
  await expect(found).toContainText(t('admin.trialUntil', { end: await siteDay(page, end) }))
  await emailTo(owner.email, `O seu período grátis vai até ${end.split('-').reverse().join('/')}`)
  const path = `/api/v1/admin/owners/${owner.id}/trial`
  expect(await refusal((await adminApi()).put(path, { endsOn: addDays(today(), -1) }))).toBe('400 subscription.trial.date')
  const fresh = await newOwner({ documents: false })
  expect(await refusal((await adminApi()).put(`/api/v1/admin/owners/${fresh.id}/trial`, { endsOn: end }))).toBe('409 subscription.trial.notStarted')
})

test('email settings: a test email, a server that does not answer, and saving', async ({ as }) => {
  const page = await as('admin')
  await page.goto('/admin/email')
  const host = page.getByLabel(t('admin.mail.host'))
  const port = page.getByLabel(t('admin.mail.port'), { exact: true })
  await expect(host).toHaveValue('127.0.0.1')
  await expect(page.getByLabel(t('admin.mail.testTo'))).toHaveValue(ADMIN.email)

  const to = `teste.${unique()}@kubata.test`
  await page.getByLabel(t('admin.mail.testTo')).fill(to)
  await page.getByRole('button', { name: t('admin.mail.sendTest') }).click()
  await expect(page.getByRole('status')).toHaveText(t('admin.mail.testSent', { to }))
  await emailTo(to, 'Teste de email do Kubata Stay')

  // Only tried, not saved: nothing listens on this port
  await port.fill('1')
  await page.getByRole('button', { name: t('admin.mail.sendTest') }).click()
  await expect(page.getByRole('alert')).toContainText(t('errors.mail.sendFailed'))
  await port.fill('11025')

  await page.getByLabel(t('admin.mail.fromName')).fill('Kubata Stay Testes')
  await page.getByRole('button', { name: t('host.save') }).click()
  await expect(page.getByRole('status')).toHaveText(t('admin.mail.saved'))
  await page.reload()
  await expect(page.getByLabel(t('admin.mail.fromName'))).toHaveValue('Kubata Stay Testes')

  // The usual port follows the kind of security
  await page.getByLabel(t('admin.mail.security')).selectOption('SSL')
  await expect(port).toHaveValue('465')
  await page.getByLabel(t('admin.mail.security')).selectOption('STARTTLS')
  await expect(port).toHaveValue('587')
})

test('an admin password needs 12 characters', async () => {
  const change = (await adminApi()).put('/api/v1/me/password', { currentPassword: ADMIN.password, newPassword: 'curta-1234' })
  expect(await refusal(change)).toBe('400 account.password.tooShortForAdmin')
})
