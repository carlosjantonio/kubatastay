import { API } from './env.ts'

export class ApiFailure extends Error {
  readonly status: number
  readonly code: string | undefined

  constructor(request: string, status: number, body: string) {
    super(`${request} answered ${status}: ${body.slice(0, 300)}`)
    this.status = status
    try {
      this.code = JSON.parse(body).code
    } catch {
      this.code = undefined
    }
  }
}

/** Calls the API directly, to prepare what a test needs or to check what the site does not show. */
export class Api {
  readonly token: string | null

  constructor(token: string | null = null) {
    this.token = token
  }

  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  async call<T = any>(method: string, path: string, body?: unknown): Promise<T> {
    const isForm = body instanceof FormData
    const response = await fetch(API + path, {
      method,
      headers: {
        ...(this.token && { Authorization: `Bearer ${this.token}` }),
        ...(body !== undefined && !isForm && { 'Content-Type': 'application/json' }),
      },
      body: body === undefined ? undefined : isForm ? body : JSON.stringify(body),
    })
    const text = await response.text()
    if (!response.ok) throw new ApiFailure(`${method} ${path}`, response.status, text)
    return (text && response.headers.get('content-type')?.includes('json') ? JSON.parse(text) : undefined) as T
  }

  get = <T = any>(path: string) => this.call<T>('GET', path)
  post = <T = any>(path: string, body?: unknown) => this.call<T>('POST', path, body)
  put = <T = any>(path: string, body?: unknown) => this.call<T>('PUT', path, body)
  delete = (path: string) => this.call('DELETE', path)
}

/** The error a call is expected to be refused with, as "409 booking.noRooms". */
export async function refusal(call: Promise<unknown>): Promise<string> {
  try {
    await call
  } catch (error) {
    if (error instanceof ApiFailure) return [error.status, error.code].filter(Boolean).join(' ')
    throw error
  }
  return 'accepted'
}
