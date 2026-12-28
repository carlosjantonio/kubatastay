import { test as base, expect, type BrowserContext, type Locator, type Page } from '@playwright/test'
import { Api } from './api.ts'
import { ADMIN, SITE } from './env.ts'
import { t } from './text.ts'
import type { Person } from './world.ts'

export { expect }

interface Fixtures {
  /** A page where this person is signed in, in a browser of their own. */
  as: (who: Person | 'admin') => Promise<Page>
}

async function prepare(context: BrowserContext, crashes: string[]) {
  // The map's pictures come from the internet; the tests do without
  await context.route('https://tile.openstreetmap.org/**', (route) => route.abort())
  context.on('weberror', (error) => crashes.push(String(error.error())))
}

/** Also fails a test when any page it used threw an error that nothing handled. */
export const test = base.extend<Fixtures & { crashes: string[] }>({
  crashes: [async ({}, use) => {
    const crashes: string[] = []
    await use(crashes)
    expect(crashes, 'errors nothing handled').toEqual([])
  }, { auto: true }],

  context: async ({ context, crashes }, use) => {
    await prepare(context, crashes)
    await use(context)
  },

  as: async ({ browser, crashes, contextOptions }, use) => {
    const contexts: BrowserContext[] = []
    await use(async (who) => {
      const { token } = who === 'admin' ? await adminLogin() : who.api
      const context = await browser.newContext({
        ...contextOptions,
        storageState: { cookies: [], origins: [{ origin: SITE, localStorage: [{ name: 'kubatastay.token', value: token! }] }] },
      })
      contexts.push(context)
      await prepare(context, crashes)
      return context.newPage()
    })
    await Promise.all(contexts.map((c) => c.close()))
  },
})

const adminLogin = async () =>
  new Api((await new Api().post('/api/v1/auth/login', { identifier: ADMIN.email, password: ADMIN.password })).accessToken)

/** A date as the site writes it. Asked of the browser, because Node may know other month names. */
export const siteDay = (page: Page, day: string) =>
  page.evaluate((d) => new Intl.DateTimeFormat('pt-AO', { day: 'numeric', month: 'short', year: 'numeric', timeZone: 'UTC' }).format(new Date(`${d}T00:00:00Z`)), day)

/** The button of a day on the calendar, after turning to its month. */
export async function calendarDay(page: Page, day: string): Promise<Locator> {
  const month = await page.evaluate((d) => new Intl.DateTimeFormat('pt-AO', { month: 'long', year: 'numeric', timeZone: 'UTC' }).format(new Date(`${d}T00:00:00Z`)), day)
  const shown = page.locator('.month strong')
  await expect(shown).toBeVisible()
  for (let i = 0; i < 24 && (await shown.textContent()) !== month; i++) {
    const before = (await shown.textContent())!
    await page.getByRole('button', { name: t('calendar.next') }).click()
    await expect(shown).not.toHaveText(before)
  }
  await expect(shown).toHaveText(month)
  return page.locator('.month-grid button.day').nth(Number(day.slice(8)) - 1)
}

export async function pickStay(page: Page, checkIn: string, checkOut: string) {
  await (await calendarDay(page, checkIn)).click()
  await (await calendarDay(page, checkOut)).click()
}

/** Steps that ask for an explanation: opens the form, writes it and sends. */
export async function withReason(scope: Locator | Page, action: string, reason: string) {
  await scope.getByRole('button', { name: action, exact: true }).click()
  await scope.locator('.reason-form textarea').fill(reason)
  await scope.locator('.reason-form').getByRole('button', { name: action, exact: true }).click()
}

/** The card in a list that mentions this. */
export const card = (page: Page, text: string) => page.locator('li.card', { hasText: text })
