const API_URL = import.meta.env.VITE_API_URL ?? 'http://localhost:8080'
const TOKEN_KEY = 'kubatastay.token'

export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY)
}

export function setToken(token: string | null) {
  if (token) localStorage.setItem(TOKEN_KEY, token)
  else localStorage.removeItem(TOKEN_KEY)
}

/** An API error. code is a stable key from the backend, translated under errors.* */
export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly fields: Record<string, string>
  readonly missing: string[]

  constructor(status: number, code: string, message: string, fields: Record<string, string> = {}, missing: string[] = []) {
    super(message)
    this.status = status
    this.code = code
    this.fields = fields
    this.missing = missing
  }
}

/** Turns an API path such as a photo url into a full address. */
export function apiUrl(path: string): string {
  return `${API_URL}${path}`
}

async function send(method: string, path: string, body?: unknown): Promise<Response> {
  const headers: Record<string, string> = { Accept: 'application/json' }
  const isForm = body instanceof FormData
  if (body !== undefined && !isForm) headers['Content-Type'] = 'application/json'
  const token = getToken()
  if (token) headers.Authorization = `Bearer ${token}`

  let response: Response
  try {
    response = await fetch(`${API_URL}${path}`, {
      method,
      headers,
      body: body === undefined ? undefined : isForm ? body : JSON.stringify(body),
    })
  } catch {
    throw new ApiError(0, 'network', 'Network error')
  }

  if (!response.ok) {
    const problem = await response.json().catch(() => ({}))
    throw new ApiError(
      response.status,
      problem.code ?? `http.${response.status}`,
      problem.detail ?? response.statusText,
      problem.fields ?? {},
      problem.missing ?? [],
    )
  }
  return response
}

async function request<T>(method: string, path: string, body?: unknown): Promise<T> {
  const response = await send(method, path, body)
  if (response.status === 204 || response.status === 202) return undefined as T
  return response.json() as Promise<T>
}

export const apiGet = <T>(path: string) => request<T>('GET', path)
export const apiPost = <T>(path: string, body?: unknown) => request<T>('POST', path, body)
export const apiPut = <T>(path: string, body?: unknown) => request<T>('PUT', path, body)
/** A file that needs a signed-in user, so an <img> can't load it by itself. */
export const apiBlob = (path: string) => send('GET', path).then((response) => response.blob())
export const apiDelete = (path: string) => request<void>('DELETE', path)
