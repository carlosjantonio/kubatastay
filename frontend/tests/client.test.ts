import { beforeEach, expect, test, vi } from 'vitest'
import { ApiError, apiDelete, apiGet, apiPost, apiUrl, getToken, setToken } from '../src/shared/api/client'

const fetchMock = vi.fn<typeof fetch>()
const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status })
const sent = () => fetchMock.mock.calls[0][1]!

beforeEach(() => {
  const stored = new Map<string, string>()
  vi.stubGlobal('localStorage', {
    getItem: (key: string) => stored.get(key) ?? null,
    setItem: (key: string, value: string) => stored.set(key, value),
    removeItem: (key: string) => stored.delete(key),
  })
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
})

test('requests carry the token of the signed-in person, and none after logging out', async () => {
  fetchMock.mockImplementation(async () => json({ ok: true }))
  setToken('abc')
  expect(await apiGet('/api/v1/me')).toEqual({ ok: true })
  expect(fetchMock.mock.calls[0][0]).toBe(apiUrl('/api/v1/me'))
  expect(sent().headers).toMatchObject({ Authorization: 'Bearer abc' })
  setToken(null)
  expect(getToken()).toBeNull()
  await apiGet('/api/v1/public/ping')
  expect(fetchMock.mock.calls[1][1]!.headers).not.toHaveProperty('Authorization')
})

test('objects are sent as JSON; files go as a form, whose type the browser sets', async () => {
  fetchMock.mockImplementation(async () => json({}))
  await apiPost('/x', { a: 1 })
  expect(sent()).toMatchObject({ method: 'POST', body: '{"a":1}', headers: { 'Content-Type': 'application/json' } })
  const form = new FormData()
  await apiPost('/x', form)
  expect(fetchMock.mock.calls[1][1]!.body).toBe(form)
  expect(fetchMock.mock.calls[1][1]!.headers).not.toHaveProperty('Content-Type')
})

test('answers without content are fine', async () => {
  fetchMock.mockResolvedValue(new Response(null, { status: 204 }))
  await expect(apiDelete('/x')).resolves.toBeUndefined()
})

test('errors keep the code, the bad fields and what is missing', async () => {
  fetchMock.mockResolvedValue(json({ code: 'property.incomplete', detail: 'Incomplete', missing: ['photos'], fields: { title: 'x' } }, 409))
  const error = await apiGet('/x').catch((e) => e)
  expect(error).toBeInstanceOf(ApiError)
  expect(error).toMatchObject({ status: 409, code: 'property.incomplete', message: 'Incomplete', missing: ['photos'], fields: { title: 'x' } })
})

test('an error page that is not JSON, and no connection at all', async () => {
  fetchMock.mockResolvedValueOnce(new Response('<html>', { status: 502 }))
  await expect(apiGet('/x')).rejects.toMatchObject({ status: 502, code: 'http.502' })
  fetchMock.mockRejectedValueOnce(new TypeError('Failed to fetch'))
  await expect(apiGet('/x')).rejects.toMatchObject({ status: 0, code: 'network' })
})
