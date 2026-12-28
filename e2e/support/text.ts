import en from '../../frontend/src/locales/en.json' with { type: 'json' }
import pt from '../../frontend/src/locales/pt-AO.json' with { type: 'json' }

type Tree = { [key: string]: string | Tree }

function lookup(tree: Tree, language: string, key: string, values: Record<string, string | number>): string {
  const find = (path: string) => path.split('.').reduce<string | Tree | undefined>((at, part) => (typeof at === 'object' ? at[part] : undefined), tree)
  const text = find(key) ?? find(`${key}_${new Intl.PluralRules(language).select(Number(values.count))}`)
  if (typeof text !== 'string') throw new Error(`No text for ${key}`)
  return text.replace(/\{\{(\w+)\}\}/g, (_, name) => String(values[name] ?? `{{${name}}}`))
}

/** What the site says in Portuguese for this key. Rewording a text does not break the tests. */
export const t = (key: string, values: Record<string, string | number> = {}) => lookup(pt as Tree, 'pt-AO', key, values)
export const tEn = (key: string, values: Record<string, string | number> = {}) => lookup(en as Tree, 'en', key, values)

/** 45000 as the site writes it, with non-breaking spaces. */
export const kz = (amount: number) => `${String(amount).replace(/\B(?=(\d{3})+$)/g, '\u00a0')}\u00a0Kz`
