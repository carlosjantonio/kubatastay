import { Api, refusal } from '../support/api.ts'
import { PASSWORD } from '../support/env.ts'
import { expect, test } from '../support/test.ts'
import { t, tEn } from '../support/text.ts'
import { emailTo, newDetails, newGuest, newOwner, smsCode } from '../support/world.ts'
import type { Page } from '@playwright/test'

const section = (page: Page, title: string) =>
  page.locator('.account-section').filter({ has: page.getByRole('heading', { name: title, exact: true }) })
const canLogIn = (identifier: string, password: string) => refusal(new Api().post('/api/v1/auth/login', { identifier, password }))

test('changing the name and the language', async ({ as }) => {
  const page = await as(await newGuest())
  await page.goto('/account')
  const profile = section(page, t('account.profile'))
  await profile.getByLabel(t('auth.fullName')).fill('Beatriz Neto')
  await profile.getByLabel(t('account.language')).selectOption('en')
  await profile.getByRole('button', { name: t('host.save') }).click()
  await expect(page.getByRole('status')).toHaveText(tEn('account.saved'))
  await expect(page.getByRole('heading', { name: tEn('account.title') })).toBeVisible()
  await expect(page.getByRole('link', { name: 'Beatriz' })).toBeVisible()
  await page.reload()
  await expect(page.getByRole('textbox', { name: tEn('auth.fullName') })).toHaveValue('Beatriz Neto')
})

test('saving only the name leaves the language of the site alone', async ({ as }) => {
  const page = await as(await newGuest())
  await page.goto('/account')
  await page.getByRole('button', { name: 'Switch to English' }).click()
  await page.getByRole('textbox', { name: tEn('auth.fullName') }).fill('Rosa Lima')
  await section(page, tEn('account.profile')).getByRole('button', { name: tEn('host.save') }).click()
  await expect(page.getByRole('status')).toHaveText(tEn('account.saved'))
  await page.reload()
  await expect(page.getByRole('heading', { name: tEn('account.title') })).toBeVisible()
})

test('changing the email needs the password and tells the old address', async ({ as }) => {
  const guest = await newGuest()
  const { email } = newDetails('Nova')
  const page = await as(guest)
  await page.goto('/account')
  const form = section(page, t('auth.email'))
  const change = form.getByRole('button', { name: t('account.changeEmail') })
  await expect(change).toBeDisabled()
  await form.getByLabel(t('account.newEmail')).fill(email)
  await form.getByLabel(t('account.currentPassword')).fill('errada-123')
  await change.click()
  await expect(form.getByRole('alert')).toHaveText(t('errors.account.password.wrong'))
  await form.getByLabel(t('account.currentPassword')).fill(PASSWORD)
  await change.click()
  await expect(form.getByRole('status')).toHaveText(t('account.emailSaved', { email }))

  expect(await emailTo(guest.email, 'O email da sua conta')).toContain(email)
  expect(await canLogIn(email, PASSWORD)).toBe('accepted')
  expect(await canLogIn(guest.email, PASSWORD)).toMatch(/^401/)
})

test('an email or phone of someone else is refused', async ({ as }) => {
  const other = await newGuest({ phoneVerified: false })
  const page = await as(await newGuest())
  await page.goto('/account')
  const email = section(page, t('auth.email'))
  await email.getByLabel(t('account.newEmail')).fill(other.email)
  await email.getByLabel(t('account.currentPassword')).fill(PASSWORD)
  await email.getByRole('button', { name: t('account.changeEmail') }).click()
  await expect(email.getByRole('alert')).toHaveText(t('errors.auth.email.taken'))
  const phone = section(page, t('auth.phone'))
  await phone.getByLabel(t('account.newPhone')).fill(other.phone)
  await phone.getByLabel(t('account.currentPassword')).fill(PASSWORD)
  await phone.getByRole('button', { name: t('account.changePhone') }).click()
  await expect(phone.getByRole('alert')).toHaveText(t('errors.auth.phone.taken'))
})

test('a new phone has to be confirmed again, without waiting for its code', async ({ as }) => {
  const guest = await newGuest()
  const { phone } = newDetails()
  const page = await as(guest)
  await page.goto('/account')
  const form = section(page, t('auth.phone'))
  await expect(form.getByText(t('account.phoneVerified'), { exact: true })).toBeVisible()
  await form.getByLabel(t('account.newPhone')).fill(phone)
  await form.getByLabel(t('account.currentPassword')).fill(PASSWORD)
  await form.getByRole('button', { name: t('account.changePhone') }).click()
  await expect(form.getByRole('status')).toHaveText(t('account.phoneSaved'))
  await emailTo(guest.email, 'O telefone da sua conta')

  await form.getByRole('link', { name: t('verify.bannerLink') }).click()
  await page.getByRole('button', { name: t('verify.send') }).click()
  await page.getByLabel(t('verify.code')).fill(await smsCode(phone))
  await page.getByRole('button', { name: t('verify.confirm'), exact: true }).click()
  await expect(page).toHaveURL('/account')
  await expect(form.getByText(t('account.phoneVerified'), { exact: true })).toBeVisible()
})

test('changing the password', async ({ as }) => {
  const guest = await newGuest()
  const page = await as(guest)
  await page.goto('/account')
  const form = section(page, t('auth.password'))
  const fill = async (current: string, next: string, repeat: string) => {
    await form.getByLabel(t('account.currentPassword')).fill(current)
    await form.getByRole('textbox', { name: new RegExp(`^${t('account.newPassword')}`) }).fill(next)
    await form.getByLabel(t('account.repeatPassword')).fill(repeat)
    await form.getByRole('button', { name: t('account.changePassword') }).click()
  }
  await fill(PASSWORD, 'outra-senha-1', 'outra-senha-2')
  await expect(form.getByRole('alert')).toHaveText(t('account.passwordsDiffer'))
  await fill('errada-123', 'outra-senha-1', 'outra-senha-1')
  await expect(form.getByRole('alert')).toHaveText(t('errors.account.password.wrong'))
  await fill(PASSWORD, 'outra-senha-1', 'outra-senha-1')
  await expect(form.getByRole('status')).toHaveText(t('account.passwordSaved'))

  await emailTo(guest.email, 'A palavra-passe da sua conta')
  expect(await canLogIn(guest.email, 'outra-senha-1')).toBe('accepted')
  expect(await canLogIn(guest.email, PASSWORD)).toMatch(/^401/)
})

test('an owner whose ID was approved cannot change their name', async ({ as }) => {
  const page = await as(await newOwner())
  await page.goto('/account')
  const profile = section(page, t('account.profile'))
  await profile.getByLabel(t('auth.fullName')).fill('Outra Pessoa')
  await profile.getByRole('button', { name: t('host.save') }).click()
  await expect(profile.getByRole('alert')).toHaveText(t('errors.account.name.locked'))
})
