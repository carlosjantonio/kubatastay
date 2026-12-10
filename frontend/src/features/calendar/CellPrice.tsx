import { formatKz } from './money'

/** A price inside a calendar day. Phones have no room for the currency. */
export function CellPrice({ amount }: { amount: number }) {
  const [digits] = formatKz(amount).split(/\u00a0Kz$/)
  return <small>{digits}<span className="currency">{'\u00a0'}Kz</span></small>
}
