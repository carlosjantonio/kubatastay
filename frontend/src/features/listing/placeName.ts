/** Neighbourhood, city and province, without saying "Luanda, Luanda". */
export const placeName = (p: { neighbourhood: string | null; city: string; province: string }) =>
  [...new Set([p.neighbourhood, p.city, p.province].filter(Boolean))].join(', ')
