import { afterEach, describe, expect, test, vi } from 'vitest'
import { addDays, addMonths, daysBetween, formatDay, formatMoment, isDay, todayInLuanda, weekday, weekdayNames } from '../src/features/calendar/dates'

afterEach(() => vi.useRealTimers())

describe('plain days', () => {
  test('adding days crosses months, years and leap days', () => {
    expect(addDays('2026-12-31', 1)).toBe('2027-01-01')
    expect(addDays('2028-02-28', 1)).toBe('2028-02-29')
    expect(addDays('2027-03-01', -1)).toBe('2027-02-28')
  })

  test('months always start on the first, also from the 31st', () => {
    expect(addMonths('2027-01-31', 0)).toBe('2027-01-01')
    expect(addMonths('2027-01-31', 1)).toBe('2027-02-01')
    expect(addMonths('2026-12-15', 1)).toBe('2027-01-01')
    expect(addMonths('2027-01-15', -1)).toBe('2026-12-01')
  })

  test('counting nights is not thrown off by summer time', () => {
    expect(daysBetween('2027-03-27', '2027-03-29')).toBe(2)
    expect(daysBetween('2027-01-01', '2027-01-01')).toBe(0)
  })

  test('weeks start on Monday', () => {
    expect(weekday('2027-01-04')).toBe(0)
    expect(weekday('2027-01-10')).toBe(6)
    expect(weekdayNames('en')).toEqual(['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'])
  })

  test.each([['2027-01-04', true], ['2027-1-4', false], ['2027-13-01', false], ['', false], [null, false], ['2027-01-04T00:00', false]])('isDay(%s) is %s', (text, valid) => {
    expect(isDay(text)).toBe(valid)
  })
})

test('today is the day in Luanda, one hour ahead of UTC', () => {
  vi.useFakeTimers({ now: new Date('2027-01-04T22:59:00Z') })
  expect(todayInLuanda()).toBe('2027-01-04')
  vi.setSystemTime(new Date('2027-01-04T23:00:00Z'))
  expect(todayInLuanda()).toBe('2027-01-05')
})

test('dates are written in the language of the reader, and moments in Angolan time', () => {
  expect(formatDay('2027-01-04', 'en')).toBe('Jan 4, 2027')
  expect(formatDay('2027-01-04', 'pt-AO')).toMatch(/^0?4\D.*2027$/)
  expect(formatMoment('2027-01-04T23:30:00Z', 'en')).toMatch(/Jan 5.*12:30/)
})
