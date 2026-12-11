export const FILTERS = ['q', 'checkIn', 'checkOut', 'guests', 'type', 'minPrice', 'maxPrice'] as const
export type Filters = Record<(typeof FILTERS)[number], string>

export const readFilters = (params: URLSearchParams) =>
  Object.fromEntries(FILTERS.map((key) => [key, params.get(key) ?? ''])) as Filters
