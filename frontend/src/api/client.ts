import createClient, { type Middleware } from 'openapi-fetch'
import type { paths } from './schema'

/**
 * Typed client for the backend (types generated from the OpenAPI document, `npm run api:types`).
 * Auth lives in httpOnly cookies; this module only adds the CSRF header and refreshes an expired session once.
 */
const API_BASE = '/api'

function readCookie(name: string): string | undefined {
  return document.cookie
    .split('; ')
    .find((c) => c.startsWith(`${name}=`))
    ?.slice(name.length + 1)
}

let csrfReady: Promise<void> | undefined

/** Makes sure the XSRF-TOKEN cookie exists before the first state-changing request. */
export function ensureCsrf(): Promise<void> {
  if (readCookie('XSRF-TOKEN')) return Promise.resolve()
  csrfReady ??= fetch(`${API_BASE}/auth/csrf`, { credentials: 'same-origin' }).then(() => undefined)
  return csrfReady
}

let refreshing: Promise<boolean> | undefined

async function refreshSession(): Promise<boolean> {
  refreshing ??= (async () => {
    await ensureCsrf()
    const res = await fetch(`${API_BASE}/auth/refresh`, {
      method: 'POST',
      credentials: 'same-origin',
      headers: { 'X-XSRF-TOKEN': decodeURIComponent(readCookie('XSRF-TOKEN') ?? '') },
    })
    return res.ok
  })().finally(() => {
    refreshing = undefined
  })
  return refreshing
}

/** Called when the session cannot be renewed (set by the router to redirect to the login page). */
let onSessionExpired: () => void = () => {}
export function setSessionExpiredHandler(handler: () => void) {
  onSessionExpired = handler
}

const retryable = new WeakMap<Request, Request>()

const middleware: Middleware = {
  async onRequest({ request }) {
    if (request.method !== 'GET' && request.method !== 'HEAD') {
      await ensureCsrf()
      request.headers.set('X-XSRF-TOKEN', decodeURIComponent(readCookie('XSRF-TOKEN') ?? ''))
    }
    retryable.set(request, request.clone())
    return request
  },
  async onResponse({ request, response }) {
    const isAuthCall = new URL(request.url).pathname.startsWith(`${API_BASE}/auth/`)
    if (response.status !== 401 || isAuthCall) return response
    const copy = retryable.get(request)
    if (copy && (await refreshSession())) {
      return fetch(copy)
    }
    onSessionExpired()
    return response
  },
}

export const api = createClient<paths>({ baseUrl: API_BASE, credentials: 'same-origin' })
api.use(middleware)

/** Turkish message from an RFC 9457 problem detail, or a generic fallback. */
export function problemMessage(error: unknown, fallback = 'Bir şeyler ters gitti. Tekrar deneyin.'): string {
  if (error && typeof error === 'object' && 'detail' in error && typeof error.detail === 'string') {
    return error.detail
  }
  return fallback
}
