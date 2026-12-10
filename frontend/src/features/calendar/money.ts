/** Whole kwanza, e.g. "45 000 Kz". */
export const formatKz = (amount: number) =>
  `${String(amount).replace(/\B(?=(\d{3})+$)/g, ' ')} Kz`
