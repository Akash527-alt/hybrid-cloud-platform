const API = 'http://localhost:8082/api'

export async function api(path, options = {}) {
  let res
  try {
    res = await fetch(API + path, {
      headers: { 'Content-Type': 'application/json' },
      ...options,
    })
  } catch {
    throw new Error('Cannot reach the backend on port 8082. Is it running?')
  }
  if (!res.ok) {
    let msg = `${res.status} ${res.statusText}`
    try {
      const body = await res.json()
      msg = body.message || body.detail || JSON.stringify(body)
    } catch { /* keep default message */ }
    throw new Error(msg)
  }
  return res.status === 204 ? null : res.json()
}
