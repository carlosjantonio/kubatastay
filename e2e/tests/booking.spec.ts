import { refusal } from '../support/api.ts'
import { addDays, monday, today } from '../support/dates.ts'
import { PASSWORD } from '../support/env.ts'
import { calendarDay, card, expect, pickStay, siteDay, test, withReason } from '../support/test.ts'
import { kz, t } from '../support/text.ts'
import { DOUBLE, emailTo, newBooking, newGuest, newListing, smsCode, sql } from '../support/world.ts'

test('from visitor to confirmed booking: log in, confirm the phone, ask, and get the address', async ({ page, as }) => {
  const listing = await newListing()
  const guest = await newGuest({ phoneVerified: false })
  const [checkIn, checkOut] = [monday(), addDays(monday(), 2)]
  await page.goto(`/listings/${listing.id}`)
  await pickStay(page, checkIn, checkOut)
  await page.getByRole('link', { name: t('booking.loginFirst') }).click()
  await page.getByLabel(t('auth.identifier')).fill(guest.email)
  await page.getByLabel(t('auth.password')).fill(PASSWORD)
  await page.getByRole('button', { name: t('auth.login') }).click()

  // The chosen stay is still there, through the login and the SMS
  await expect(page.locator('.quote .total')).toContainText(kz(40000))
  await page.getByRole('link', { name: t('booking.verifyFirst') }).click()
  await page.getByRole('button', { name: t('verify.send') }).click()
  await page.getByLabel(t('verify.code')).fill(await smsCode(guest.phone))
  await page.getByRole('button', { name: t('verify.confirm'), exact: true }).click()
  await page.getByLabel(t('booking.message')).fill('Chegamos por volta das 18h.')
  await page.getByRole('button', { name: t('booking.request') }).click()

  await expect(page).toHaveURL(/\/bookings\/[0-9a-f-]+$/)
  await expect(page.getByText(t('booking.status.REQUESTED'), { exact: true })).toBeVisible()
  await expect(page.locator('.stay-summary')).toContainText(kz(40000))
  await expect(page.locator('main')).not.toContainText('Rua das Acácias')
  await expect(page.locator('main')).not.toContainText(listing.owner.phone)
  await emailTo(guest.email, `Recebemos o seu pedido para ${listing.title}`)
  await emailTo(listing.owner.email, `Novo pedido de reserva de ${guest.name}`)

  const owner = await as(listing.owner)
  await owner.goto('/host/bookings')
  const request = card(owner, guest.name)
  await expect(request).toContainText('Chegamos por volta das 18h.')
  await expect(request).not.toContainText(guest.phone)
  await request.getByRole('button', { name: t('booking.confirm'), exact: true }).click()
  await expect(request).toContainText(t('booking.status.CONFIRMED'))
  await expect(request.getByRole('link', { name: guest.phone })).toBeVisible()

  expect(await emailTo(guest.email, `Reserva confirmada: ${listing.title}`)).toContain('Rua das Acácias')
  await emailTo(listing.owner.email, `Reserva confirmada: ${guest.name}`)
  await page.reload()
  await expect(page.getByText(t('booking.explain.CONFIRMED'))).toBeVisible()
  await expect(page.getByText('Rua das Acácias, n.º 12')).toBeVisible()
  await expect(page.getByRole('link', { name: listing.owner.phone })).toBeVisible()

  await owner.goto(`/host/properties/${listing.id}/calendar`)
  await expect(await calendarDay(owner, checkIn)).toHaveAccessibleName(new RegExp(t('calendar.free', { count: 1 })))
  await expect(await calendarDay(owner, checkOut)).toHaveAccessibleName(new RegExp(t('calendar.free', { count: 2 })))

  await page.goto('/bookings')
  await expect(card(page, listing.title)).toContainText(await siteDay(page, checkIn))
})

test('an owner declines a request with a reason', async ({ as }) => {
  const listing = await newListing()
  const guest = await newGuest()
  const id = await newBooking(guest, listing, { checkIn: monday() })
  const owner = await as(listing.owner)
  await owner.goto('/host/bookings')
  await withReason(card(owner, guest.name), t('booking.decline'), 'Estamos em obras')
  await expect(card(owner, guest.name)).toContainText(t('booking.status.DECLINED'))
  await expect(owner.getByText(t('booking.empty.requests'))).toBeVisible()
  expect(await emailTo(guest.email, 'não foi aceite')).toContain('Estamos em obras')
  const page = await as(guest)
  await page.goto(`/bookings/${id}`)
  await expect(page.getByText(t('booking.explain.DECLINED'))).toBeVisible()
  await expect(page.locator('main')).toContainText('Estamos em obras')
})

test('a guest withdraws a request, after thinking twice', async ({ as }) => {
  const listing = await newListing()
  const guest = await newGuest()
  const page = await as(guest)
  await page.goto(`/bookings/${await newBooking(guest, listing, { checkIn: monday() })}`)
  await page.getByRole('button', { name: t('booking.withdraw') }).click()
  await page.getByRole('button', { name: t('booking.back') }).click()
  await withReason(page, t('booking.withdraw'), '')
  await expect(page.getByText(t('booking.cancelledBy.GUEST'))).toBeVisible()
  await expect(page.getByRole('button', { name: t('booking.withdraw') })).toBeHidden()
})

test('cancelling a confirmed booking frees the nights, from either side', async ({ as }) => {
  const listing = await newListing({ home: { basePrice: 50000 } })
  const guest = await newGuest()
  const page = await as(guest)
  const owner = await as(listing.owner)

  await page.goto(`/bookings/${await newBooking(guest, listing, { checkIn: monday(), until: 'CONFIRMED' })}`)
  await withReason(page, t('booking.cancel'), 'Mudança de planos')
  await expect(page.getByText(t('booking.cancelledBy.GUEST'))).toBeVisible()
  expect(await emailTo(listing.owner.email, `Cancelamento: ${guest.name}`)).toContain('Mudança de planos')

  const again = await newBooking(guest, listing, { checkIn: monday(), until: 'CONFIRMED' })
  await owner.goto('/host/bookings')
  await withReason(card(owner, t('booking.status.CONFIRMED')), t('booking.cancel'), 'Falta de água')
  await expect(owner.getByText(t('booking.empty.current'))).toBeVisible()
  expect(await emailTo(guest.email, 'foi cancelada')).toContain('Falta de água')
  await page.goto(`/bookings/${again}`)
  await expect(page.getByText(t('booking.cancelledBy.HOST'))).toBeVisible()
  await page.goto(`/listings/${listing.id}`)
  await expect(await calendarDay(page, monday())).toBeEnabled()
})

test('the stay itself: arrival, end of stay, and no steps before the day', async ({ as }) => {
  const listing = await newListing()
  const [now, later] = [await newGuest({ name: 'Hoje' }), await newGuest({ name: 'Depois' })]
  await newBooking(now, listing, { checkIn: today(), until: 'CONFIRMED' })
  const future = await newBooking(later, listing, { checkIn: monday(), until: 'CONFIRMED' })
  const owner = await as(listing.owner)
  await owner.goto('/host/bookings')
  await expect(card(owner, later.name).getByRole('button', { name: t('booking.checkInGuest') })).toBeHidden()
  expect(await refusal(listing.owner.api.post(`/api/v1/host/bookings/${future}/check-in`))).toBe('409 booking.tooEarly')

  const stay = card(owner, now.name)
  await stay.getByRole('button', { name: t('booking.checkInGuest') }).click()
  await expect(stay).toContainText(t('booking.status.CHECKED_IN'))
  await stay.getByRole('button', { name: t('booking.complete') }).click()
  await expect(stay).toContainText(t('booking.status.COMPLETED'))
  await emailTo(now.email, 'Como foi a sua estadia')
  await emailTo(listing.owner.email, `Como foi receber ${now.name}`)
})

test('a guest who does not arrive is marked and the rooms are free again', async ({ as }) => {
  const listing = await newListing({ home: { basePrice: 50000 } })
  const guest = await newGuest()
  const id = await newBooking(guest, listing, { checkIn: today(), until: 'CONFIRMED' })
  const owner = await as(listing.owner)
  await owner.goto('/host/bookings')
  await card(owner, guest.name).getByRole('button', { name: t('booking.markNoShow') }).click()
  await expect(card(owner, guest.name).locator('.badge')).toHaveText(t('booking.status.NO_SHOW'))
  const page = await as(guest)
  await page.goto(`/bookings/${id}`)
  await expect(page.getByText(t('booking.explain.NO_SHOW'))).toBeVisible()
  await page.goto(`/listings/${listing.id}`)
  await expect(await calendarDay(page, today())).toBeEnabled()
})

test('an owner writes down a WhatsApp booking', async ({ as }) => {
  const listing = await newListing()
  const owner = await as(listing.owner)
  await owner.goto('/host/bookings')
  await owner.getByRole('button', { name: t('booking.log.open') }).click()
  const form = owner.locator('form.log-booking')
  const email = `whatsapp.${listing.id}@kubata.test`
  await form.getByLabel(t('booking.log.guestName')).fill('Sr. Kiala')
  await form.getByLabel(t('booking.log.guestPhone')).fill('912 345 678')
  await form.getByLabel(t('booking.log.guestEmail')).fill(email)
  await form.getByLabel(t('stay.checkIn')).fill(monday())
  await form.getByLabel(t('stay.checkOut')).fill(addDays(monday(), 3))
  await form.getByLabel(t('stay.guests'), { exact: true }).fill('5')
  await form.getByRole('button', { name: t('booking.log.save') }).click()
  await expect(form.getByRole('alert')).toHaveText(t('errors.booking.tooManyGuests'))
  await form.getByLabel(t('stay.guests'), { exact: true }).fill('4')
  await form.getByLabel(t('stay.rooms'), { exact: true }).fill('2')
  await form.getByLabel(t('booking.log.total')).fill('99000')
  await form.getByLabel(t('booking.log.note')).fill('Paga em dinheiro')
  await form.getByRole('button', { name: t('booking.log.save') }).click()

  const booking = card(owner, 'Sr. Kiala')
  for (const text of [t('booking.status.CONFIRMED'), t('booking.sources.WHATSAPP'), kz(99000), 'Paga em dinheiro', '+244912345678']) await expect(booking).toContainText(text)
  await expect(booking.getByRole('button', { name: t('messages.toGuest') })).toBeHidden()
  await emailTo(email, 'Reserva confirmada')

  // Both rooms are taken now
  await owner.getByRole('button', { name: t('booking.log.open') }).click()
  await form.getByLabel(t('booking.log.guestName')).fill('Outra pessoa')
  await form.getByLabel(t('stay.checkIn')).fill(monday())
  await form.getByLabel(t('stay.checkOut')).fill(addDays(monday(), 1))
  await form.getByRole('button', { name: t('booking.log.save') }).click()
  await expect(form.getByRole('alert')).toHaveText(t('errors.booking.noRooms'))
})

test('two guests ask for the last room: only one can be confirmed', async ({ as }) => {
  const listing = await newListing({ rooms: [{ ...DOUBLE, unitCount: 1 }] })
  const guests = await Promise.all([newGuest({ name: 'Um' }), newGuest({ name: 'Dois' })])
  const ids = await Promise.all(guests.map((g) => newBooking(g, listing, { checkIn: monday() })))
  const answers = await Promise.all(ids.map((id) => refusal(listing.owner.api.post(`/api/v1/host/bookings/${id}/confirm`))))
  expect(answers.sort()).toEqual(['409 booking.noRooms', 'accepted'])
  const owner = await as(listing.owner)
  await owner.goto('/host/bookings')
  const left = card(owner, t('booking.status.REQUESTED'))
  await left.getByRole('button', { name: t('booking.confirm'), exact: true }).click()
  await expect(left.getByRole('alert')).toHaveText(t('errors.booking.noRooms'))
})

test('when the price changes while a guest decides, they see the new total first', async ({ as }) => {
  const listing = await newListing()
  const page = await as(await newGuest())
  await page.goto(`/listings/${listing.id}`)
  await pickStay(page, monday(), addDays(monday(), 2))
  const total = page.locator('.quote .total')
  await expect(total).toContainText(kz(40000))
  await listing.owner.api.put(`/api/v1/host/properties/${listing.id}/pricing`, { roomTypeId: listing.roomTypeId, basePrice: 25000, weekendPrice: null, minStay: 1, cleaningFee: 0 })
  await page.getByRole('button', { name: t('booking.request') }).click()
  await expect(total).toContainText(kz(50000))
  await page.getByRole('button', { name: t('booking.request') }).click()
  await expect(page.locator('.stay-summary')).toContainText(kz(50000))
})

test('requests that are not allowed', async () => {
  const listing = await newListing()
  const guest = await newGuest()
  await newBooking(guest, listing, { checkIn: monday() })
  expect(await refusal(newBooking(guest, listing, { checkIn: addDays(monday(), 1) }))).toBe('409 booking.duplicate')
  expect(await refusal(newBooking(listing.owner, listing, { checkIn: monday() }))).toBe('409 booking.ownListing')
  expect(await refusal(newBooking(await newGuest({ phoneVerified: false }), listing, { checkIn: monday() }))).toBe('409 booking.phone.unverified')
  expect(await refusal(newBooking(await newGuest(), listing, { checkIn: monday(), rooms: 3 }))).toBe('409 booking.unavailable')
  expect(await refusal(newBooking(await newGuest(), listing, { checkIn: monday(), nights: 91 }))).toBe('400 calendar.stay.tooLong')
  const path = `/api/v1/host/properties/${listing.id}/room-types/${listing.roomTypeId}`
  expect(await refusal(listing.owner.api.delete(path))).toBe('409 property.roomType.hasBookings')
})

test('rooms that are booked cannot be taken off the listing', async () => {
  const listing = await newListing()
  await newBooking(await newGuest(), listing, { checkIn: monday(), rooms: 2, guests: 2, until: 'CONFIRMED' })
  const path = `/api/v1/host/properties/${listing.id}/room-types/${listing.roomTypeId}`
  const room = { name: 'Quarto Duplo', description: '', beds: '', capacity: 2 }
  expect(await refusal(listing.owner.api.put(path, { ...room, unitCount: 1 }))).toBe('409 property.roomType.booked')
  expect(await refusal(listing.owner.api.put(path, { ...room, unitCount: 3 }))).toBe('accepted')
})

test('an unanswered request expires and the guest is told', async ({ as }) => {
  test.slow() // The job that looks for them runs once a minute
  const listing = await newListing()
  const guest = await newGuest()
  const id = await newBooking(guest, listing, { checkIn: monday() })
  sql(`UPDATE bookings SET expires_at = now() - INTERVAL '1 minute' WHERE id = '${id}'`)
  expect(await refusal(listing.owner.api.post(`/api/v1/host/bookings/${id}/confirm`))).toBe('409 booking.expired')
  await emailTo(guest.email, `O seu pedido para ${listing.title} expirou`, 75_000)
  const page = await as(guest)
  await page.goto(`/bookings/${id}`)
  await expect(page.getByText(t('booking.explain.EXPIRED'))).toBeVisible()
})

test('a stay the owner forgot to end is ended after the last day', async () => {
  test.slow() // The same once-a-minute job
  const listing = await newListing()
  const guest = await newGuest()
  const id = await newBooking(guest, listing, { checkIn: today(), until: 'CHECKED_IN' })
  sql(`UPDATE bookings SET check_in = '${addDays(today(), -3)}', check_out = '${addDays(today(), -1)}' WHERE id = '${id}'`)
  await expect.poll(async () => (await guest.api.get(`/api/v1/bookings/${id}`)).status, { timeout: 75_000 }).toBe('COMPLETED')
})
