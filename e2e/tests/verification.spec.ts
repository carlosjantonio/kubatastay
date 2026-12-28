import { refusal } from '../support/api.ts'
import { card, expect, test, withReason } from '../support/test.ts'
import { t } from '../support/text.ts'
import { emailTo, newOwner, PDF, photo, PNG, sendDocuments } from '../support/world.ts'

const pdf = { name: 'contrato.pdf', mimeType: 'application/pdf', buffer: PDF }

test('documents are sent, refused with a reason, sent again and approved', async ({ as }) => {
  const owner = await newOwner({ documents: false })
  const page = await as(owner)
  const admin = await as('admin')
  const send = page.getByRole('button', { name: t('verification.send') })

  await page.goto('/host/verification')
  await expect(page.getByText(t('verification.explain.NONE'))).toBeVisible()
  await page.locator('input[name=id]').setInputFiles(photo('bi.png'))
  await page.locator('input[name=proof]').setInputFiles(pdf)
  await send.click()
  await expect(page.getByText(t('verification.explain.PENDING'))).toBeVisible()
  await expect(send).toBeHidden()

  await admin.goto('/admin/verifications')
  const request = card(admin, owner.name)
  await expect(request).toContainText(owner.phone)
  await request.getByRole('button', { name: t('admin.showDocument') }).first().click()
  const image = request.getByRole('img', { name: t('verification.idTypes.BI') })
  await expect.poll(() => image.evaluate((e: HTMLImageElement) => e.naturalWidth)).toBeGreaterThan(0)
  await request.getByRole('button', { name: t('admin.showDocument') }).click()
  await expect(request.getByRole('link', { name: t('admin.openPdf') })).toHaveAttribute('href', /^blob:/)
  await withReason(request, t('admin.reject'), 'A fotografia está desfocada')
  await expect(request).toBeHidden()

  expect(await emailTo(owner.email, 'Precisamos de outros documentos')).toContain('A fotografia está desfocada')
  await page.reload()
  await expect(page.getByText('A fotografia está desfocada')).toBeVisible()
  await page.getByLabel(t('verification.idType')).selectOption('PASSPORT')
  await page.locator('input[name=id]').setInputFiles(photo('passaporte.png'))
  await page.locator('input[name=proof]').setInputFiles(pdf)
  await send.click()
  await expect(page.getByText(t('verification.explain.PENDING'))).toBeVisible()

  await admin.reload()
  await expect(request).toContainText(t('verification.idTypes.PASSPORT'))
  await request.getByRole('button', { name: t('admin.approve') }).click()
  await expect(request).toBeHidden()
  await emailTo(owner.email, 'foi verificada')
  await page.reload()
  await expect(page.getByText(t('verification.explain.APPROVED'))).toBeVisible()
})

test('files that are too large or of another type are refused', async ({ as }) => {
  const page = await as(await newOwner({ documents: false }))
  await page.goto('/host/verification')
  await page.locator('input[name=proof]').setInputFiles(pdf)
  await page.locator('input[name=id]').setInputFiles({ ...pdf, buffer: Buffer.concat([PDF, Buffer.alloc(10 * 1024 * 1024)]) })
  await page.getByRole('button', { name: t('verification.send') }).click()
  await expect(page.getByRole('alert')).toHaveText(t('errors.verification.file.tooLarge'))
  // The name says PDF, the content does not
  await page.locator('input[name=id]').setInputFiles({ ...pdf, buffer: Buffer.from('<html>') })
  await page.getByRole('button', { name: t('verification.send') }).click()
  await expect(page.getByRole('alert')).toHaveText(t('errors.verification.file.type'))
})

test('documents cannot be sent twice or decided twice', async ({ as }) => {
  const owner = await newOwner({ documents: false })
  await sendDocuments(owner)
  expect(await refusal(sendDocuments(owner))).toBe('409 verification.alreadySent')

  const [first, second] = [await as('admin'), await as('admin')]
  await Promise.all([first.goto('/admin/verifications'), second.goto('/admin/verifications')])
  await expect(card(second, owner.name)).toBeVisible()
  await card(first, owner.name).getByRole('button', { name: t('admin.approve') }).click()
  await expect(card(first, owner.name)).toBeHidden()
  await card(second, owner.name).getByRole('button', { name: t('admin.approve') }).click()
  await expect(second.getByRole('alert')).toHaveText(t('errors.verification.notPending'))
  await expect(card(second, owner.name)).toBeHidden()
})

test('PNG used by these tests is a real picture', async ({ page }) => {
  const width = await page.evaluate(async (data) => (await createImageBitmap(await (await fetch(data)).blob())).width, `data:image/png;base64,${PNG.toString('base64')}`)
  expect(width).toBe(1)
})
