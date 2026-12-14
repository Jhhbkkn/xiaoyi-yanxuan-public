import { reactive } from 'vue'

export interface AuthUser { id: number; username: string; displayName?: string; roles: string[] }

export class AuthRequestError extends Error {
  status?: number
  timedOut?: boolean
  constructor(message: string, status?: number, timedOut = false) {
    super(message)
    this.name = 'AuthRequestError'
    this.status = status
    this.timedOut = timedOut
  }
}

const key = 'xiaoyi-auth-token'
const DEFAULT_AUTH_TIMEOUT_MS = 8_000

function readStoredToken(): string {
  const fromSession = typeof sessionStorage !== 'undefined' ? sessionStorage.getItem(key) : null
  const fromLocal = typeof localStorage !== 'undefined' ? localStorage.getItem(key) : null
  return fromSession || fromLocal || ''
}

function clearStoredTokens() {
  if (typeof localStorage !== 'undefined') localStorage.removeItem(key)
  if (typeof sessionStorage !== 'undefined') sessionStorage.removeItem(key)
}

export const auth = reactive<{
  token: string
  user: AuthUser | null
  initializing: boolean
  restoreError: string
}>({
  token: readStoredToken(),
  user: null,
  initializing: false,
  restoreError: '',
})

let inflightRestore: Promise<void> | null = null

export async function authRequest<T>(
  path: string,
  body?: unknown,
  options?: { token?: string; timeoutMs?: number; method?: 'GET' | 'POST' },
): Promise<T> {
  const method = options?.method ?? (body !== undefined ? 'POST' : 'GET')
  const bearer = options?.token !== undefined ? options.token : (method === 'GET' ? auth.token : '')
  const timeoutMs = options?.timeoutMs ?? DEFAULT_AUTH_TIMEOUT_MS
  const controller = typeof AbortController !== 'undefined' ? new AbortController() : null
  let timedOut = false
  const timer = controller && timeoutMs > 0
    ? setTimeout(() => { timedOut = true; controller.abort() }, timeoutMs)
    : null
  try {
    const response = await fetch(`/api/auth/${path}`, {
      method,
      headers: {
        'Content-Type': 'application/json',
        ...(bearer ? { Authorization: `Bearer ${bearer}` } : {}),
      },
      ...(body !== undefined ? { body: JSON.stringify(body) } : {}),
      ...(controller ? { signal: controller.signal } : {}),
    })
    const result = await response.json().catch(() => ({})) as { success?: boolean; data?: T; message?: string }
    if (!response.ok || !result.success) {
      throw new AuthRequestError(result.message || '请求失败，请稍后重试', response.status)
    }
    return result.data as T
  } catch (error) {
    if (error instanceof AuthRequestError) throw error
    if (timedOut) throw new AuthRequestError('请求超时，请检查网络连接后重试', undefined, true)
    throw new AuthRequestError(error instanceof Error && error.message ? error.message : '网络连接异常，请稍后重试')
  } finally {
    if (timer !== null) clearTimeout(timer)
  }
}

export function logout() {
  auth.token = ''
  auth.user = null
  auth.initializing = false
  auth.restoreError = ''
  clearStoredTokens()
}

/** Clears local session only if the active token still matches the token that triggered the 401. */
export function clearExpiredSession(sentToken?: string): boolean {
  if (!sentToken || !auth.token || auth.token !== sentToken) return false
  logout()
  return true
}

/** Signs out the current login session: revokes current jti token on server (best-effort) and clears local state. */
export async function signOutSession() {
  const currentToken = auth.token
  logout()
  if (!currentToken) return
  try {
    await authRequest<void>('logout', undefined, { method: 'POST', token: currentToken, timeoutMs: 5_000 })
  } catch {
    // Local session is already cleared; network failure should never block user sign-out.
  }
}

export function restoreAuth(options?: { timeoutMs?: number }): Promise<void> {
  if (!auth.token) {
    auth.initializing = false
    auth.restoreError = ''
    return Promise.resolve()
  }
  if (inflightRestore) return inflightRestore
  const sentToken = auth.token
  auth.initializing = true
  auth.restoreError = ''
  let task!: Promise<void>
  task = (async () => {
    try {
      const user = await authRequest<AuthUser>('me', undefined, {
        method: 'GET',
        token: sentToken,
        timeoutMs: options?.timeoutMs ?? DEFAULT_AUTH_TIMEOUT_MS,
      })
      if (auth.token === sentToken) {
        auth.user = user
        auth.restoreError = ''
      }
    } catch (error) {
      if (auth.token !== sentToken) return
      // Only explicit 401 from /auth/me confirms the token is invalid/revoked.
      // Network glitches, timeouts, 5xx, or 403 must never wipe a remembered token.
      if (error instanceof AuthRequestError && error.status === 401) {
        logout()
      } else {
        auth.restoreError = error instanceof Error ? error.message : '暂无法验证登录状态，请稍后重试'
      }
    } finally {
      if (inflightRestore === task) inflightRestore = null
      if (auth.token === sentToken || !auth.token) auth.initializing = false
    }
  })()
  inflightRestore = task
  return task
}

export function waitForAuthReady(): Promise<void> {
  if (inflightRestore) return inflightRestore
  if (auth.token && !auth.user && !auth.restoreError) return restoreAuth()
  return Promise.resolve()
}

export async function login(identity: string, password: string, role: string, remember: boolean) {
  const data = await authRequest<{ accessToken: string; user: AuthUser }>('login', { identity, password, role })
  logout()
  auth.token = data.accessToken
  auth.user = data.user
  const storage = remember
    ? (typeof localStorage !== 'undefined' ? localStorage : null)
    : (typeof sessionStorage !== 'undefined' ? sessionStorage : null)
  storage?.setItem(key, data.accessToken)
}
