import { after, beforeEach, test } from 'node:test'
import assert from 'node:assert/strict'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'

class MemoryStorage {
  values = new Map()
  getItem(k) { return this.values.get(k) ?? null }
  setItem(k, v) { this.values.set(k, String(v)) }
  removeItem(k) { this.values.delete(k) }
  clear() { this.values.clear() }
}

globalThis.localStorage = new MemoryStorage()
globalThis.sessionStorage = new MemoryStorage()

const root = fileURLToPath(new URL('../', import.meta.url))
const server = await createServer({
  configFile: false,
  root,
  appType: 'custom',
  resolve: { alias: { '@': fileURLToPath(new URL('../src', import.meta.url)) } },
  server: { middlewareMode: true, hmr: false },
  optimizeDeps: { noDiscovery: true },
})

const { auth, logout, restoreAuth, signOutSession, clearExpiredSession } = await server.ssrLoadModule('/src/stores/auth.ts')
const { resolveApiTimeout } = await server.ssrLoadModule('/src/api/http.ts')
const { resolveSafeRedirect } = await server.ssrLoadModule('/src/router/guards.ts')
const originalFetch = globalThis.fetch

const jsonResponse = (status, data, message) => ({
  ok: status >= 200 && status < 300,
  status,
  json: async () => ({ success: status >= 200 && status < 300, data, message }),
})

beforeEach(() => {
  logout()
  localStorage.clear()
  sessionStorage.clear()
})

after(async () => {
  globalThis.fetch = originalFetch
  await server.close()
})

test('restoreAuth preserves remembered token on network failure, timeout, 503, and 403', async () => {
  localStorage.setItem('xiaoyi-auth-token', 'remembered-token')
  auth.token = 'remembered-token'

  // Network error
  globalThis.fetch = async () => { throw new Error('network down') }
  await restoreAuth()
  assert.equal(auth.token, 'remembered-token')
  assert.equal(localStorage.getItem('xiaoyi-auth-token'), 'remembered-token')
  assert.equal(auth.initializing, false)
  assert.ok(auth.restoreError.length > 0)

  // Timeout abort
  globalThis.fetch = (_url, opts) => new Promise((_resolve, reject) => {
    opts.signal.addEventListener('abort', () => reject(new DOMException('Aborted', 'AbortError')))
  })
  await restoreAuth({ timeoutMs: 25 })
  assert.equal(auth.token, 'remembered-token')
  assert.match(auth.restoreError, /超时/)

  // 503 server error
  globalThis.fetch = async () => jsonResponse(503, null, '服务暂不可用')
  await restoreAuth()
  assert.equal(auth.token, 'remembered-token')

  // 403 permission error must not wipe session
  globalThis.fetch = async () => jsonResponse(403, null, '没有权限')
  await restoreAuth()
  assert.equal(auth.token, 'remembered-token')
})

test('restoreAuth clears session only on explicit 401 from /auth/me', async () => {
  localStorage.setItem('xiaoyi-auth-token', 'expired-token')
  auth.token = 'expired-token'
  globalThis.fetch = async () => jsonResponse(401, null, '需要登录')

  await restoreAuth()
  assert.equal(auth.token, '')
  assert.equal(auth.user, null)
  assert.equal(localStorage.getItem('xiaoyi-auth-token'), null)
})

test('clearExpiredSession only signs out when active token matches the request token', () => {
  auth.token = 'new-session-token'
  auth.user = { id: 2, username: 'u2', roles: ['USER'] }
  localStorage.setItem('xiaoyi-auth-token', 'new-session-token')

  // Late 401 from old token or anonymous request must not clear new session
  assert.equal(clearExpiredSession('old-session-token'), false)
  assert.equal(clearExpiredSession(''), false)
  assert.equal(auth.token, 'new-session-token')
  assert.equal(auth.user.id, 2)

  // Matching token clears session
  assert.equal(clearExpiredSession('new-session-token'), true)
  assert.equal(auth.token, '')
  assert.equal(auth.user, null)
})

test('signOutSession clears local state and sends POST /api/auth/logout with current bearer token', async () => {
  localStorage.setItem('xiaoyi-auth-token', 'session-abc')
  auth.token = 'session-abc'
  auth.user = { id: 1, username: 'u1', roles: ['USER'] }
  let seen = null
  globalThis.fetch = async (url, options) => {
    seen = { url, options }
    return jsonResponse(200, null, '已退出当前登录会话')
  }

  await signOutSession()
  assert.equal(auth.token, '')
  assert.equal(auth.user, null)
  assert.equal(localStorage.getItem('xiaoyi-auth-token'), null)
  assert.equal(seen.url, '/api/auth/logout')
  assert.equal(seen.options.method, 'POST')
  assert.equal(seen.options.headers.Authorization, 'Bearer session-abc')
})

test('resolveApiTimeout rejects empty, zero, and negative values', () => {
  assert.equal(resolveApiTimeout(''), 10_000)
  assert.equal(resolveApiTimeout('   '), 10_000)
  assert.equal(resolveApiTimeout(undefined), 10_000)
  assert.equal(resolveApiTimeout('0'), 10_000)
  assert.equal(resolveApiTimeout('-500'), 10_000)
  assert.equal(resolveApiTimeout('15000'), 15_000)
})

test('resolveSafeRedirect allows internal paths and blocks open redirects or admin escalation', () => {
  assert.equal(resolveSafeRedirect('/profile?tab=1', '/', false), '/profile?tab=1')
  assert.equal(resolveSafeRedirect('/compare?add=1', '/', false), '/compare?add=1')
  assert.equal(resolveSafeRedirect('//evil.example/phish', '/', false), '/')
  assert.equal(resolveSafeRedirect('https://evil.example', '/', false), '/')
  assert.equal(resolveSafeRedirect('/login?redirect=/profile', '/', false), '/')
  assert.equal(resolveSafeRedirect('/admin', '/', false), '/')
  assert.equal(resolveSafeRedirect('/admin?tab=users', '/admin', true), '/admin?tab=users')
})
