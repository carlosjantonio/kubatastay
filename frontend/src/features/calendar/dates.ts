// Days are plain YYYY-MM-DD strings, so the visitor's time zone never shifts them.

const at = (day: string) => new Date(`${day}T00:00:00Z`)
const toDay = (date: Date) => date.toISOString().slice(0, 10)

/** A real date written as YYYY-MM-DD. */
export const isDay = (text: string | null): text is string =>
  /^\d{4}-\d{2}-\d{2}$/.test(text ?? '') && !Number.isNaN(at(text!).getTime())

export function addDays(day: string, count: number): string {
  const date = at(day)
  date.setUTCDate(date.getUTCDate() + count)
  return toDay(date)
}

export const daysBetween = (from: string, to: string) => (at(to).getTime() - at(from).getTime()) / 86_400_000

/** First day of the month "count" months after the one "day" is in. */
export function addMonths(day: string, count: number): string {
  const date = at(`${day.slice(0, 7)}-01`)
  date.setUTCMonth(date.getUTCMonth() + count)
  return toDay(date)
}

/** Monday is 0, Sunday is 6. */
export const weekday = (day: string) => (at(day).getUTCDay() + 6) % 7

/** The date in Angola now; the API sends its own "today" with every calendar. */
export const todayInLuanda = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'Africa/Luanda' }).format(new Date())

export const formatDay = (day: string, language: string) =>
  new Intl.DateTimeFormat(language, { day: 'numeric', month: 'short', year: 'numeric', timeZone: 'UTC' }).format(at(day))

export const formatMonth = (day: string, language: string) =>
  new Intl.DateTimeFormat(language, { month: 'long', year: 'numeric', timeZone: 'UTC' }).format(at(day))

/** A moment in Angola's time, e.g. when a request lapses. */
export const formatMoment = (iso: string, language: string) =>
  new Intl.DateTimeFormat(language, {
    day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit', timeZone: 'Africa/Luanda',
  }).format(new Date(iso))

/** Monday to Sunday in three letters ("short" is the whole word in pt-AO). 2024-01-01 was a Monday. */
export const weekdayNames = (language: string) =>
  Array.from({ length: 7 }, (_, i) =>
    new Intl.DateTimeFormat(language, { weekday: 'short', timeZone: 'UTC' }).format(at(addDays('2024-01-01', i))).slice(0, 3))
