import { Api, refusal } from '../support/api.ts'
import { expect, test, withReason } from '../support/test.ts'
import { t, tEn } from '../support/text.ts'
import { DESCRIPTION, emailTo, newListing, newOwner, photo, sendDocuments, unique } from '../support/world.ts'
import type { Page } from '@playwright/test'

const review = (page: Page, title: string) => page.locator('li.review', { hasText: title })

test('an owner creates a guesthouse with rooms and photos, and it goes live after review', async ({ as, page: visitor }) => {
  const owner = await newOwner({ documents: false })
  const title = `Pensão ${unique()}`
  const page = await as(owner)
  await page.goto('/host')
  await page.getByRole('link', { name: t('host.newListing') }).click()
  await expect(page.getByLabel(t('host.form.whatsapp'))).toHaveValue(owner.phone)
  await page.getByLabel(t('host.form.title')).fill(title)
  await page.getByLabel(t('host.form.city')).fill('Lobito')
  await page.getByRole('button', { name: t('host.createDraft') }).click()
  await expect(page.getByText(t('listing.status.DRAFT'), { exact: true })).toBeVisible()

  await page.getByRole('button', { name: t('host.submit') }).click()
  await expect(page.getByRole('alert')).toHaveText(t('errors.property.incomplete'))
  for (const missing of ['description', 'address', 'photos', 'roomTypes']) {
    await expect(page.getByText(t(`host.missing.${missing}`))).toBeVisible()
  }

  await expect(page.getByRole('radio', { name: t('listing.types.HOTEL') })).toBeDisabled()
  await page.getByLabel(t('host.form.description')).fill(DESCRIPTION)
  await page.getByLabel(t('host.form.province')).fill('Benguela')
  await page.getByLabel(t('host.form.neighbourhood')).fill('Restinga')
  await page.getByLabel(t('host.form.address')).fill('Rua da Praia, n.º 7')
  await page.getByLabel(t('host.form.latitude')).fill('-12.335')
  await page.getByLabel(t('host.form.longitude')).fill('13.558')
  await page.getByLabel(t('host.form.checkIn')).fill('15:00')
  await page.getByLabel(t('host.form.checkOut')).fill('10:30')
  await page.getByLabel(t('listing.amenities.WIFI')).check()
  await page.getByLabel(t('listing.amenities.POOL')).check()
  await page.getByLabel(t('host.form.houseRules')).fill('Silêncio a partir das 22h.')
  await page.getByLabel(t('listing.policies.STRICT')).check()
  await page.getByRole('button', { name: t('host.save') }).click()
  await expect(page.getByText(t('host.saved'), { exact: true })).toBeVisible()

  await page.getByLabel(t('host.rooms.name')).fill('Suite')
  await page.getByLabel(t('host.rooms.beds')).fill('1 cama king')
  await page.getByLabel(t('host.rooms.capacity')).fill('3')
  await page.getByLabel(t('host.rooms.unitCount')).fill('2')
  await page.getByRole('button', { name: t('host.rooms.add') }).click()
  const room = page.locator('.rooms li')
  await expect(room).toContainText('Suite')
  await expect(room).toContainText(t('host.rooms.count', { count: 2 }))

  const photos = page.locator('.photo-grid li')
  await page.locator('input[type=file]').setInputFiles(['a.png', 'b.png', 'c.png', 'd.png'].map(photo))
  await expect(photos).toHaveCount(4)
  const third = await photos.nth(2).locator('img').getAttribute('src')
  await photos.nth(2).getByRole('button', { name: t('host.photos.makeCover') }).click()
  await expect(photos.first().locator('img')).toHaveAttribute('src', third!)
  await photos.last().getByRole('button', { name: t('host.remove') }).click()
  await expect(photos).toHaveCount(3)

  await page.getByRole('button', { name: t('host.submit') }).click()
  await expect(page.getByText(t('host.pendingNote'))).toBeVisible()
  const address = page.url().replace('/host/properties/', '/listings/')
  await visitor.goto(address)
  await expect(visitor.getByText(t('listing.notFound'))).toBeVisible()

  // Not before the owner's documents are approved
  const admin = await as('admin')
  await admin.goto('/admin')
  await expect(review(admin, title)).toContainText(t('admin.unverified'))
  await expect(review(admin, title).getByRole('button', { name: t('admin.approve') })).toBeDisabled()
  await sendDocuments(owner)
  await admin.goto('/admin/verifications')
  await admin.locator('li.card', { hasText: owner.name }).getByRole('button', { name: t('admin.approve') }).click()
  await expect(admin.locator('li.card', { hasText: owner.name })).toBeHidden()
  await admin.goto('/admin')
  await review(admin, title).getByRole('button', { name: t('admin.approve') }).click()
  await expect(review(admin, title)).toBeHidden()
  await emailTo(owner.email, `${title} está publicado`)

  await page.reload()
  await page.getByRole('link', { name: t('host.viewLive') }).click()
  await visitor.reload()
  for (const p of [page, visitor]) await expect(p.getByRole('heading', { name: title })).toBeVisible()
  for (const text of [DESCRIPTION, 'Silêncio a partir das 22h.', '1 cama king', t('listing.amenities.POOL'), t('listing.policies.STRICT'), t('listing.checkIn', { time: '15:00' })]) {
    await expect(visitor.locator('article')).toContainText(text)
  }
  await expect(visitor.locator('.gallery img')).toHaveCount(3)
  await expect.poll(() => visitor.locator('.gallery img').first().evaluate((e: HTMLImageElement) => e.naturalWidth)).toBeGreaterThan(0)
  await expect(visitor.locator('body')).not.toContainText('Rua da Praia')
})

test('a whole home needs the number of guests and has no room types', async ({ as }) => {
  const page = await as(await newOwner())
  const title = `Casa ${unique()}`
  await page.goto('/host/properties/new')
  await page.getByRole('radio', { name: t('listing.types.HOME') }).check()
  await page.getByLabel(t('host.form.title')).fill(title)
  await page.getByLabel(t('host.form.city')).fill('Lubango')
  await page.getByRole('button', { name: t('host.createDraft') }).click()
  await expect(page.getByRole('heading', { name: t('host.photos.title') })).toBeVisible()
  await expect(page.getByRole('heading', { name: t('listing.rooms'), exact: true })).toBeHidden()
  await page.getByRole('button', { name: t('host.submit') }).click()
  await expect(page.getByText(t('host.missing.maxGuests'))).toBeVisible()
  await expect(page.getByText(t('host.missing.roomTypes'))).toBeHidden()
  await page.getByLabel(t('host.form.maxGuests')).fill('5')
  await page.getByRole('button', { name: t('host.save') }).click()
  await expect(page.getByText(t('host.saved'), { exact: true })).toBeVisible()
  await page.getByRole('button', { name: t('host.submit') }).click()
  await expect(page.getByText(t('host.missing.photos'))).toBeVisible()
  await expect(page.getByText(t('host.missing.maxGuests'))).toBeHidden()
})

test('the editor refuses a wrong WhatsApp number and files that are not pictures', async ({ as }) => {
  const listing = await newListing({ until: 'DRAFT', photos: 0 })
  const page = await as(listing.owner)
  await page.goto(`/host/properties/${listing.id}`)
  await expect(page.getByRole('heading', { name: listing.title })).toBeVisible()
  await page.getByLabel(t('host.form.whatsapp')).fill('123')
  await page.getByRole('button', { name: t('host.save') }).click()
  await expect(page.getByRole('alert')).toHaveText(t('errors.property.whatsapp.invalid'))
  await page.locator('input[type=file]').setInputFiles({ name: 'foto.png', mimeType: 'image/png', buffer: Buffer.from('not a picture') })
  await expect(page.getByRole('alert')).toHaveText(t('errors.property.photo.type'))
  await expect(page.locator('.photo-grid li')).toHaveCount(0)
})

test('the editor waits for the saved listing before anyone can type', async ({ as }) => {
  const listing = await newListing({ until: 'DRAFT' })
  const page = await as(listing.owner)
  let answer = () => {}
  const slow = new Promise<void>((resolve) => { answer = resolve })
  await page.route(`**/api/v1/host/properties/${listing.id}`, async (route) => {
    await slow
    await route.continue()
  })
  const asked = page.waitForRequest(`**/api/v1/host/properties/${listing.id}`)
  await page.goto(`/host/properties/${listing.id}`)
  await asked
  await expect(page.locator('.editor')).toBeVisible()
  await expect(page.getByLabel(t('host.form.whatsapp'))).toBeHidden()
  answer()
  await expect(page.getByLabel(t('host.form.title'))).toHaveValue(listing.title)
})

test('text not saved yet stays when rooms, photos or the language change', async ({ as }) => {
  const listing = await newListing({ until: 'DRAFT' })
  const page = await as(listing.owner)
  await page.goto(`/host/properties/${listing.id}`)
  const city = page.getByLabel(t('host.form.city'))
  await city.fill('Malanje')
  await page.locator('.rooms li').getByRole('button', { name: t('host.remove') }).click()
  await expect(page.locator('.rooms li')).toHaveCount(0)
  await expect(city).toHaveValue('Malanje')

  const photos = page.locator('.photo-grid li')
  const before = await photos.count()
  await page.locator('input[type=file]').setInputFiles(photo('nova.png'))
  await expect(photos).toHaveCount(before + 1)
  await expect(city).toHaveValue('Malanje')

  await page.getByRole('button', { name: 'Switch to English' }).click()
  await expect(page.getByRole('button', { name: tEn('host.save') })).toBeVisible()
  await page.waitForLoadState('networkidle')
  await expect(page.getByLabel(tEn('host.form.city'))).toHaveValue('Malanje')
  await page.getByRole('button', { name: tEn('host.save') }).click()
  await expect(page.getByText(tEn('host.saved'), { exact: true })).toBeVisible()
  await page.reload() // Back to Portuguese: the switch is not remembered
  await expect(city).toHaveValue('Malanje')
})

test('a room type can be removed until someone books it', async ({ as }) => {
  const listing = await newListing({ until: 'DRAFT' })
  const page = await as(listing.owner)
  await page.goto(`/host/properties/${listing.id}`)
  const room = page.locator('.rooms li')
  await room.getByRole('button', { name: t('host.remove') }).click()
  await expect(room).toHaveCount(0)
})

test('a draft can be deleted after confirming, a live listing cannot', async ({ as }) => {
  const listing = await newListing({ until: 'DRAFT' })
  const page = await as(listing.owner)
  await page.goto(`/host/properties/${listing.id}`)
  page.once('dialog', (dialog) => dialog.dismiss())
  await page.getByRole('button', { name: t('host.delete') }).click()
  await expect(page.getByRole('heading', { name: listing.title })).toBeVisible()
  page.once('dialog', (dialog) => dialog.accept())
  await page.getByRole('button', { name: t('host.delete') }).click()
  await expect(page).toHaveURL('/host')
  await expect(page.getByText(t('host.empty'))).toBeVisible()

  const live = await newListing({ owner: listing.owner })
  await page.goto(`/host/properties/${live.id}`)
  await expect(page.getByRole('link', { name: t('host.viewLive') })).toBeVisible()
  await expect(page.getByRole('button', { name: t('host.delete') })).toBeHidden()
  expect(await refusal(live.owner.api.delete(`/api/v1/host/properties/${live.id}`))).toBe('409 property.status.notDeletable')
})

test('a refused listing shows the reason and can be sent again', async ({ as }) => {
  const listing = await newListing({ until: 'PENDING_REVIEW' })
  const admin = await as('admin')
  await admin.goto('/admin')
  await withReason(review(admin, listing.title), t('admin.reject'), 'Faltam fotografias dos quartos')
  await expect(review(admin, listing.title)).toBeHidden()
  await admin.getByRole('button', { name: t('listing.status.REJECTED') }).click()
  await expect(review(admin, listing.title)).toContainText('Faltam fotografias dos quartos')
  expect(await emailTo(listing.owner.email, 'precisa de alterações')).toContain('Faltam fotografias dos quartos')

  const page = await as(listing.owner)
  await page.goto('/host')
  await expect(page.getByText(t('host.rejectedBecause', { reason: 'Faltam fotografias dos quartos' }))).toBeVisible()
  await page.getByRole('link', { name: listing.title }).click()
  await page.getByRole('button', { name: t('host.submit') }).click()
  await expect(page.getByText(t('listing.status.PENDING_REVIEW'), { exact: true })).toBeVisible()
})

test('pausing hides a live listing until it is resumed', async ({ as, page: visitor }) => {
  const listing = await newListing()
  const admin = await as('admin')
  await admin.goto('/admin')
  await admin.getByRole('button', { name: t('listing.status.APPROVED') }).click()
  await withReason(review(admin, listing.title), t('admin.pause'), 'Queixa de um hóspede')
  await expect(review(admin, listing.title)).toBeHidden()
  expect(await emailTo(listing.owner.email, 'está suspenso')).toContain('Queixa de um hóspede')
  await visitor.goto(`/listings/${listing.id}`)
  await expect(visitor.getByText(t('listing.notFound'))).toBeVisible()
  const owner = await as(listing.owner)
  await owner.goto('/host')
  await expect(owner.getByText(t('host.pausedBecause', { reason: 'Queixa de um hóspede' }))).toBeVisible()

  await admin.getByRole('button', { name: t('listing.status.PAUSED') }).click()
  await review(admin, listing.title).getByRole('button', { name: t('admin.resume') }).click()
  await expect(review(admin, listing.title)).toBeHidden()
  await emailTo(listing.owner.email, 'outra vez publicado')
  await visitor.reload()
  await expect(visitor.getByRole('heading', { name: listing.title })).toBeVisible()
})

test('the public API rounds the location and leaves the address out', async () => {
  const listing = await newListing()
  const shown = await new Api().get(`/api/v1/public/properties/${listing.id}`)
  expect(shown).toMatchObject({ approxLatitude: -12.34, approxLongitude: 13.56 })
  expect(JSON.stringify(shown)).not.toContain('Rua das Acácias')
  expect(JSON.stringify(shown)).not.toContain('12.33512')
})
