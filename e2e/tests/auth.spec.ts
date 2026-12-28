import { PASSWORD } from '../support/env.ts'
import { expect, test } from '../support/test.ts'
import { t } from '../support/text.ts'
import { newDetails, newGuest, smsCode } from '../support/world.ts'
import type { Page } from '@playwright/test'

async function fillSignUp(page: Page, details: ReturnType<typeof newDetails>) {
  await page.getByLabel(t('auth.fullName')).fill(details.fullName)
  await page.getByLabel(t('auth.email'), { exact: true }).fill(details.email)
  await page.getByLabel(t('auth.phone'), { exact: true }).fill(details.phone)
  await page.getByLabel(t('auth.password')).fill(details.password)
}

async function logIn(page: Page, identifier: string, password = PASSWORD) {
  await page.getByLabel(t('auth.identifier')).fill(identifier)
  await page.getByLabel(t('auth.password')).fill(password)
  await page.getByRole('button', { name: t('auth.login') }).click()
}

test('a guest signs up and confirms the phone by SMS', async ({ page }) => {
  const details = newDetails()
  await page.goto('/login')
  await page.getByRole('link', { name: t('auth.register') }).click()
  await expect(page.getByLabel(t('auth.types.GUEST'))).toBeChecked()
  await fillSignUp(page, details)
  await page.getByRole('button', { name: t('auth.register') }).click()

  await expect(page).toHaveURL('/verify-phone')
  await expect(page.getByText(t('verify.intro', { phone: details.phone }))).toBeVisible()
  await expect(page.getByText(t('verify.banner'))).toBeVisible()
  await page.getByRole('button', { name: t('verify.send') }).click()

  const code = await smsCode(details.phone)
  const field = page.getByLabel(t('verify.code'))
  await field.fill(code === '111111' ? '222222' : '111111')
  await page.getByRole('button', { name: t('verify.confirm'), exact: true }).click()
  await expect(page.getByRole('alert')).toHaveText(t('errors.auth.code.invalid'))
  await page.getByRole('button', { name: t('verify.resend') }).click()
  await expect(page.getByRole('alert')).toHaveText(t('errors.auth.phone.tooSoon'))

  await field.fill(code)
  await page.getByRole('button', { name: t('verify.confirm'), exact: true }).click()
  await expect(page).toHaveURL('/')
  await expect(page.getByText(t('verify.banner'))).toBeHidden()
  await page.goto('/verify-phone')
  await expect(page.getByText(t('verify.done'))).toBeVisible()
})

test('an owner signs up from "list your place", types a local phone number and leaves the SMS for later', async ({ page }) => {
  const details = newDetails('Marta')
  await page.goto('/')
  await page.getByRole('link', { name: t('nav.host') }).click()
  await expect(page.getByLabel(t('auth.types.HOST'))).toBeChecked()
  await fillSignUp(page, { ...details, phone: details.phone.replace('+244', '') })
  await page.getByRole('button', { name: t('auth.register') }).click()
  await expect(page.getByText(t('verify.intro', { phone: details.phone }))).toBeVisible()
  await page.getByRole('button', { name: t('verify.later') }).click()
  await page.getByRole('link', { name: t('nav.dashboard') }).click()
  await expect(page.getByText(t('host.empty'))).toBeVisible()
  await page.getByRole('link', { name: t('verify.bannerLink') }).click()
  await expect(page).toHaveURL('/verify-phone')
})

test('a property manager gets the owner area', async ({ page }) => {
  await page.goto('/register')
  await page.getByLabel(t('auth.types.PROPERTY_MANAGER')).check()
  await fillSignUp(page, newDetails('Teresa'))
  await page.getByRole('button', { name: t('auth.register') }).click()
  await page.getByRole('link', { name: t('nav.received') }).click()
  await expect(page.getByRole('heading', { name: t('booking.received') })).toBeVisible()
})

test('sign-up refuses a taken email, a taken phone, a wrong phone and a short password', async ({ page }) => {
  const taken = await newGuest({ phoneVerified: false })
  const submit = page.getByRole('button', { name: t('auth.register') })
  await page.goto('/register')

  await fillSignUp(page, { ...newDetails(), email: taken.email.toUpperCase() })
  await submit.click()
  await expect(page.getByRole('alert')).toHaveText(t('errors.auth.email.taken'))

  await fillSignUp(page, { ...newDetails(), phone: taken.phone })
  await submit.click()
  await expect(page.getByRole('alert')).toHaveText(t('errors.auth.phone.taken'))

  await fillSignUp(page, { ...newDetails(), phone: '12345' })
  await submit.click()
  await expect(page.getByRole('alert')).toHaveText(t('errors.auth.phone.invalid'))

  await fillSignUp(page, { ...newDetails(), password: 'curta' })
  await submit.click()
  expect(await page.getByLabel(t('auth.password')).evaluate((e: HTMLInputElement) => e.validity.valid)).toBe(false)
  await expect(page).toHaveURL('/register')
})

test('people log in with email or phone, stay signed in, and log out', async ({ page }) => {
  const guest = await newGuest({ name: 'Rosa' })
  await page.goto('/login')
  await logIn(page, guest.email, 'errada-123')
  await expect(page.getByRole('alert')).toHaveText(t('errors.auth.credentials.invalid'))
  await logIn(page, `ninguem.${guest.email}`)
  await expect(page.getByRole('alert')).toHaveText(t('errors.auth.credentials.invalid'))

  await logIn(page, guest.email)
  await expect(page.getByRole('link', { name: 'Rosa' })).toBeVisible()
  await page.reload()
  await expect(page.getByRole('link', { name: 'Rosa' })).toBeVisible()
  await page.getByRole('button', { name: t('nav.logout') }).click()
  await page.getByRole('link', { name: t('nav.login') }).click()

  await logIn(page, guest.phone.replace('+244', ''))
  await expect(page.getByRole('link', { name: 'Rosa' })).toBeVisible()
})

test('logging in brings people back to the page they wanted', async ({ page }) => {
  const guest = await newGuest()
  await page.goto('/account')
  await expect(page).toHaveURL('/login')
  await logIn(page, guest.email)
  await expect(page).toHaveURL('/account')
})

test('a session that is no longer valid ends quietly', async ({ page }) => {
  await page.goto('/')
  await page.evaluate(() => localStorage.setItem('kubatastay.token', 'expired'))
  await page.goto('/bookings')
  await expect(page).toHaveURL('/login')
  expect(await page.evaluate(() => localStorage.getItem('kubatastay.token'))).toBeNull()
})
