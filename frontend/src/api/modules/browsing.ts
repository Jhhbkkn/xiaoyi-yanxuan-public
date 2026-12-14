import { comparisonError } from './comparison'
import { http } from '../http'

export interface BrowsingItem { itemKey: string; school: string; majorId: string | null; major: string | null; viewedAt: string }
export interface BrowsingListing { records: BrowsingItem[]; clearedAt: string | null; dropped: boolean | null; revision: number }
interface ApiResponse<T> { success: boolean; data: T; message?: string }

async function request<T>(token: string, config: { url: string; method: 'GET' | 'PUT' | 'DELETE'; data?: unknown; params?: unknown }): Promise<T> {
  const response = await http.request<ApiResponse<T>>({ ...config, headers: { Authorization: `Bearer ${token}` } })
  if (!response.data.success) throw new Error(response.data.message || '浏览记录请求失败，请重试。')
  return response.data.data
}

export const listBrowsing = (token: string) => request<BrowsingListing>(token, { url: '/browsing', method: 'GET' })
export const upsertBrowsing = (token: string, body: { itemKey: string; school: string; majorId?: string | null; major?: string | null; viewedAt: string; baseRevision: number }) =>
  request<BrowsingListing>(token, { url: '/browsing', method: 'PUT', data: body })
export const deleteBrowsing = (token: string, itemKey: string, baseRevision: number) =>
  request<BrowsingListing>(token, { url: `/browsing/${encodeURIComponent(itemKey)}`, method: 'DELETE', params: { baseRevision } })
export const clearBrowsing = (token: string, baseRevision: number) =>
  request<{ clearedAt: string; revision: number }>(token, { url: '/browsing', method: 'DELETE', params: { baseRevision } })

export { comparisonError }
