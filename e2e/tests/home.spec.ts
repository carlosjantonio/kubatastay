import { PASSWORD } from '../support/env.ts'
import { expect, test } from '../support/test.ts'
import { t, tEn } from '../support/text.ts'
import { newGuest } from '../support/world.ts'

test('the site speaks Portuguese first and switches to English and back', async ({ page }) => {
  await page.goto('/')
  await expect(page.getByRole('heading', { name: t('search.title') })).toBeVisible()
  await page.getByRole('button', { name: 'Switch to English' }).click()
  await expect(page.getByRole('heading', { name: tEn('search.title') })).toBeVisible()
  await page.getByRole('link', { name: tEn('nav.login') }).click()
  await expect(page.getByRole('heading', { name: tEn('auth.title') })).toBeVisible()
  await page.getByRole('button', { name: 'Mudar para português' }).click()
  await expect(page.getByRole('heading', { name: t('auth.title') })).toBeVisible()
  await page.getByRole('link', { name: t('app.name') }).click()
  await expect(page).toHaveURL('/')
})

test('the chosen language is still there after a reload and after logging in', async ({ page }) => {
  const guest = await newGuest()
  await page.goto('/')
  await expect(page.locator('html')).toHaveAttribute('lang', 'pt-AO')
  await page.getByRole('button', { name: 'Switch to English' }).click()
  await page.reload()
  await expect(page.getByRole('heading', { name: tEn('search.title') })).toBeVisible()
  await expect(page.locator('html')).toHaveAttribute('lang', 'en')

  await page.goto('/login')
  await page.getByLabel(tEn('auth.identifier')).fill(guest.email)
  await page.getByLabel(tEn('auth.password')).fill(PASSWORD)
  await page.getByRole('button', { name: tEn('auth.login') }).click()
  await expect(page.getByRole('link', { name: tEn('nav.trips') })).toBeVisible()
})

test('the photos of Angola can be browsed, paused and credit their authors', async ({ page }) => {
  await page.clock.install()
  await page.goto('/')
  const caption = page.locator('.slide-caption')
  await expect(caption).toContainText(t('places.leba.name'))
  await expect(caption.getByRole('link')).toHaveCount(2)
  await page.getByRole('button', { name: t('places.next') }).click()
  await expect(caption).toContainText(t('places.kalandula.name'))
  await page.getByRole('button', { name: t('places.previous') }).click()
  await page.getByRole('button', { name: t('places.previous') }).click()
  await expect(caption).toContainText(t('places.namibe.name'))

  // Choosing a photo stops the show
  await page.clock.runFor(20_000)
  await expect(caption).toContainText(t('places.namibe.name'))
  await page.getByRole('button', { name: t('places.play') }).click()
  await page.clock.runFor(6_500)
  await expect(caption).toContainText(t('places.leba.name'))
  await page.getByRole('button', { name: t('places.pause') }).click()
  await page.clock.runFor(20_000)
  await expect(caption).toContainText(t('places.leba.name'))
})

test('the photos stand still for people who turned movement off', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await page.goto('/')
  await expect(page.getByRole('button', { name: t('places.play') })).toBeVisible()
})

test('when the server cannot be reached, the search says so', async ({ page }) => {
  await page.route('**/api/v1/public/search*', (route) => route.abort())
  await page.goto('/')
  await expect(page.getByRole('alert')).toHaveText(t('errors.network'))
})
