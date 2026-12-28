import { readdirSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import { expect, test } from 'vitest'
import en from '../src/locales/en.json'
import pt from '../src/locales/pt-AO.json'

type Tree = { [key: string]: string | Tree }
const flat = (tree: Tree, path = ''): [string, string][] =>
  Object.entries(tree).flatMap(([key, value]) => (typeof value === 'string' ? [[path + key, value] as [string, string]] : flat(value, `${path}${key}.`)))
const texts = { pt: new Map(flat(pt)), en: new Map(flat(en)) }
const names = (text: string) => [...text.matchAll(/\{\{(\w+)\}\}/g)].map((m) => m[1]).sort()

test('Portuguese and English have the same texts, none empty', () => {
  expect([...texts.en.keys()].sort()).toEqual([...texts.pt.keys()].sort())
  for (const [key, text] of [...texts.pt, ...texts.en]) expect(text.trim(), key).not.toBe('')
})

test('both languages fill in the same values', () => {
  for (const [key, text] of texts.pt) expect(names(texts.en.get(key)!), key).toEqual(names(text))
})

const files = (folder: string, ending: string) =>
  readdirSync(folder, { recursive: true, encoding: 'utf8' }).filter((name) => name.endsWith(ending)).map((name) => readFileSync(join(folder, name), 'utf8'))

test('every text the pages ask for exists', () => {
  const asked = files(join(import.meta.dirname, '../src'), '.tsx').flatMap((code) => [...code.matchAll(/\bt\('([\w.]+)'/g)].map((m) => m[1]))
  expect(asked.length).toBeGreaterThan(200)
  expect(asked.filter((key) => !texts.pt.has(key) && !texts.pt.has(`${key}_other`))).toEqual([])
})

test('every error the backend can answer with has a text', () => {
  const code = files(join(import.meta.dirname, '../../backend/src/main/java'), '.java').join('\n')
  const codes = [...code.matchAll(/(?:ApiException\.\w+\(|HttpStatus\.\w+,\s*)"([\w.]+)"/g)].map((m) => m[1])
  expect(codes.length).toBeGreaterThan(40)
  // Only for a signed-in person whose account is gone, and accounts cannot be deleted yet
  const known = ['auth.user.missing']
  expect([...new Set(codes)].filter((c) => !texts.pt.has(`errors.${c}`) && !known.includes(c))).toEqual([])
})
