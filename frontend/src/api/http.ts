import axios, { AxiosError, AxiosHeaders } from 'axios'
import { clearExpiredSession } from '@/stores/auth'

export interface ApiError {
  code: string
  message: string
  status?: number
  details?: unknown
  /** 后端 409 冲突体（type / currentRevision / current / differences）原样保留。 */
  data?: unknown
}

export function resolveApiTimeout(raw: unknown): number {
  if (raw === undefined || raw === null || String(raw).trim() === '') return 10_000
  const parsed = Number(raw)
  return Number.isFinite(parsed) && parsed > 0 ? parsed : 10_000
}

function extractBearerToken(headers: unknown): string {
  if (!headers) return ''
  let authHeader: unknown
  if (headers instanceof AxiosHeaders) {
    authHeader = headers.get('Authorization')
  } else if (typeof headers === 'object') {
    const record = headers as Record<string, unknown>
    authHeader = record.Authorization ?? record.authorization
  }
  if (typeof authHeader !== 'string') return ''
  return authHeader.startsWith('Bearer ') ? authHeader.slice(7).trim() : ''
}

export const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/api',
  timeout: resolveApiTimeout(import.meta.env.VITE_API_TIMEOUT_MS),
  withCredentials: true,
  headers: { Accept: 'application/json' },
})

export function toApiError(error: AxiosError): ApiError {
  const responseData = error.response?.data as { code?: string; message?: string; details?: unknown; data?: unknown } | undefined
  return {
    code: responseData?.code || error.code || 'REQUEST_FAILED',
    message: responseData?.message || '请求未完成，请稍后重试。',
    status: error.response?.status,
    details: responseData?.details ?? responseData?.data,
    data: responseData?.data,
  }
}

http.interceptors.response.use(
  (response) => response,
  (error: AxiosError) => {
    // Only clear session on 401 when the request carried the current session token.
    // Anonymous 401s (e.g. failed login), late 401s from a previous token, and 403s never sign out the user.
    if (error.response?.status === 401) {
      const sentToken = extractBearerToken(error.config?.headers)
      if (sentToken) clearExpiredSession(sentToken)
    }
    return Promise.reject(toApiError(error))
  },
)

// 需要鉴权的 API 模块按请求传入当前令牌；此实例不持有账号状态。
