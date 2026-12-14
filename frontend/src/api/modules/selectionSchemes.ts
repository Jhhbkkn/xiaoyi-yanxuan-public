import { comparisonError, conflictPayload } from './comparison'
import type { ApiError } from '../http'
import { http } from '../http'
import type { SelectionForm } from '@/features/recommendation/form'

export interface SelectionScheme {
  clientKey: string
  title: string
  form: SelectionForm
  count: number
  revision: number
  createdAt: string
  updatedAt: string
}
export interface DeleteResult { clientKey: string; deleted: boolean; revision: number | null }
interface ApiResponse<T> { success: boolean; data: T; message?: string }

async function request<T>(token: string, config: { url: string; method: 'GET' | 'POST' | 'PUT' | 'DELETE'; data?: unknown; params?: unknown }): Promise<T> {
  const response = await http.request<ApiResponse<T>>({ ...config, headers: { Authorization: `Bearer ${token}` } })
  if (!response.data.success) throw new Error(response.data.message || '择校方案请求失败，请重试。')
  return response.data.data
}

export const listSelectionSchemes = (token: string) => request<SelectionScheme[]>(token, { url: '/selection-schemes', method: 'GET' })
export const createSelectionScheme = (token: string, body: { clientKey: string; title: string; form: SelectionForm; count: number; createdAt: string }) =>
  request<SelectionScheme>(token, { url: '/selection-schemes', method: 'POST', data: body })
export const updateSelectionScheme = (token: string, clientKey: string, body: { title: string; form: SelectionForm; count: number; baseRevision: number }) =>
  request<SelectionScheme>(token, { url: `/selection-schemes/${encodeURIComponent(clientKey)}`, method: 'PUT', data: body })
export const deleteSelectionScheme = (token: string, clientKey: string, baseRevision: number) =>
  request<DeleteResult>(token, { url: `/selection-schemes/${encodeURIComponent(clientKey)}`, method: 'DELETE', params: { baseRevision } })

export { comparisonError, conflictPayload }
export type { ApiError }
