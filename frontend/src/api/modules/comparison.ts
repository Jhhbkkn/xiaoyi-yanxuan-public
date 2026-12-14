import { http, type ApiError } from '../http'
import type { ComparisonRef } from '@/features/comparison/data'

export type ValidationStatus = 'OK' | 'STALE' | 'MISSING' | 'INVALID'
export type ConflictType = 'REVISION_CONFLICT' | 'DATA_CHANGED' | 'DELETED'

export interface Difference { field: string; submitted: unknown; current: unknown; reason: string }
export interface Validation {
  position: number
  original: ComparisonRef | null
  status: ValidationStatus
  current: ComparisonRef | null
  differences: Difference[]
}
export interface CurrentState { selected: ComparisonRef[]; revision: number; updatedAt: string | null; validation: Validation[] }
export interface Scheme {
  clientKey: string; title: string; entries: ComparisonRef[]; revision: number
  createdAt: string; updatedAt: string; stale: boolean; validation: Validation[]
}
export interface DeleteResult { clientKey: string; deleted: boolean; revision: number | null }
export interface ConflictPayload {
  type: ConflictType
  clientKey: string | null
  currentRevision: number | null
  current: CurrentState | Scheme | null
  differences: Validation[]
}
interface ApiResponse<T> { success: boolean; data: T; message?: string }

async function request<T>(token: string, config: { url: string; method: 'GET' | 'POST' | 'PUT' | 'DELETE'; data?: unknown; params?: unknown }): Promise<T> {
  const response = await http.request<ApiResponse<T>>({
    ...config, headers: { Authorization: `Bearer ${token}` },
  })
  if (!response.data.success) throw new Error(response.data.message || '对比请求失败，请重试。')
  return response.data.data
}

export const getCurrent = (token: string) => request<CurrentState>(token, { url: '/comparison/current', method: 'GET' })
export const putCurrent = (token: string, selected: ComparisonRef[], baseRevision: number) =>
  request<CurrentState>(token, { url: '/comparison/current', method: 'PUT', data: { selected, baseRevision } })
export const listSchemes = (token: string) => request<Scheme[]>(token, { url: '/comparison/schemes', method: 'GET' })
export const createScheme = (token: string, body: { clientKey: string; title: string; entries: ComparisonRef[]; createdAt: string }) =>
  request<Scheme>(token, { url: '/comparison/schemes', method: 'POST', data: body })
export const updateScheme = (token: string, clientKey: string, body: { title: string; entries: ComparisonRef[]; baseRevision: number }) =>
  request<Scheme>(token, { url: `/comparison/schemes/${encodeURIComponent(clientKey)}`, method: 'PUT', data: body })
export const deleteScheme = (token: string, clientKey: string, baseRevision: number) =>
  request<DeleteResult>(token, { url: `/comparison/schemes/${encodeURIComponent(clientKey)}`, method: 'DELETE', params: { baseRevision } })

/** 409 响应体里的冲突数据；其他错误返回 null。 */
export function conflictPayload(error: unknown): ConflictPayload | null {
  const value = error as Partial<ApiError> | null
  if (value?.status !== 409) return null
  const data = value.data as Partial<ConflictPayload> | undefined
  return data && typeof data.type === 'string' ? data as ConflictPayload : null
}

export function comparisonError(error: unknown): string {
  const detail = error as Partial<ApiError> | null
  if (detail?.status === 401) return '登录已过期，请重新登录后重试。'
  return detail?.message || '暂时无法连接服务，请稍后重试。'
}
