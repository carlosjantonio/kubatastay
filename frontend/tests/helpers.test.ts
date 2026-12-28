import { expect, test } from 'vitest'
import { formatKz } from '../src/features/calendar/money'
import { placeName } from '../src/features/listing/placeName'
import { readFilters } from '../src/features/search/filters'

test.each([[0, '0 Kz'], [999, '999 Kz'], [1000, '1 000 Kz'], [45000, '45 000 Kz'], [1234567, '1 234 567 Kz']])('%d is written as %s', (amount, text) => {
  expect(formatKz(amount).replaceAll('\u00a0', ' ')).toBe(text)
})

test('prices never break over two lines', () => {
  expect(formatKz(45000)).not.toContain(' ')
})

test('places are not said twice', () => {
  expect(placeName({ neighbourhood: 'Miramar', city: 'Luanda', province: 'Luanda' })).toBe('Miramar, Luanda')
  expect(placeName({ neighbourhood: null, city: 'Lobito', province: 'Benguela' })).toBe('Lobito, Benguela')
})

test('the search in the address bar becomes filters, and unknown parts are ignored', () => {
  expect(readFilters(new URLSearchParams('q=Lobito&guests=2&view=map&x=1'))).toEqual({
    q: 'Lobito', guests: '2', checkIn: '', checkOut: '', type: '', minPrice: '', maxPrice: '',
  })
})
