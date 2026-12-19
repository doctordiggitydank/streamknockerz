// The REST root of the StreamKnockerz element. Same origin as the whole Dank
// Productions board, so the site's shared Twitch session (localStorage key
// ftm.sessionSecret) works here without any extra flow. The board's legacy
// serve-prefix mount WINS over this element's rs.root (same ElementPathResolver
// priority the website's SK_API fix documents) — so the default is the path the
// element actually serves. ?api= overrides for dev.
const params = typeof location !== 'undefined' ? new URLSearchParams(location.search) : new URLSearchParams()
export const API_BASE = params.get('api') || '/app/rest/streamknockerz'

const STORAGE_SECRET = 'ftm.sessionSecret'
const STORAGE_USER = 'ftm.user'

export function sessionSecret() {
  const fromQuery = params.get('token')
  if (fromQuery) return fromQuery
  try {
    return localStorage.getItem(STORAGE_SECRET)
  } catch {
    return null
  }
}

export function cachedUser() {
  try {
    const raw = localStorage.getItem(STORAGE_USER)
    return raw ? JSON.parse(raw) : null
  } catch {
    return null
  }
}

function headers(extra = {}) {
  const secret = sessionSecret()
  return secret ? { 'Elements-SessionSecret': secret, ...extra } : { ...extra }
}

export async function get(path) {
  const res = await fetch(API_BASE + path, { headers: headers() })
  if (!res.ok) {
    let detail = res.statusText
    try { detail = (await res.json()).errorMessage || detail } catch { /* shape varies */ }
    const err = new Error(detail)
    err.status = res.status
    throw err
  }
  return res.json()
}

export async function post(path, body) {
  const res = await fetch(API_BASE + path, {
    method: 'POST',
    headers: headers(body ? { 'Content-Type': 'application/json' } : {}),
    body: body === undefined ? undefined : JSON.stringify(body),
  })
  if (!res.ok) {
    let detail = res.statusText
    try { detail = (await res.json()).errorMessage || detail } catch { /* shape varies */ }
    const err = new Error(detail)
    err.status = res.status
    throw err
  }
  return res.json()
}

export async function put(path, body) {
  const res = await fetch(API_BASE + path, {
    method: 'PUT',
    headers: headers(body ? { 'Content-Type': 'application/json' } : {}),
    body: body === undefined ? undefined : JSON.stringify(body),
  })
  if (!res.ok) {
    let detail = res.statusText
    try { detail = (await res.json()).errorMessage || detail } catch { /* shape varies */ }
    const err = new Error(detail)
    err.status = res.status
    throw err
  }
  return res.json()
}

export async function del(path) {
  const res = await fetch(API_BASE + path, { method: 'DELETE', headers: headers() })
  if (!res.ok) {
    let detail = res.statusText
    try { detail = (await res.json()).errorMessage || detail } catch { /* shape varies */ }
    const err = new Error(detail)
    err.status = res.status
    throw err
  }
  return res.json()
}
