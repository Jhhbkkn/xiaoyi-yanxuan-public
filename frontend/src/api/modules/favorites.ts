import { http } from '../http'
export interface FavoriteMajor { school: string; id: string; name: string; college?: string; available?: boolean }
export interface Favorites { schools: string[]; majors: FavoriteMajor[] }
export async function favoriteRequest(token: string, method: 'GET' | 'PUT' | 'DELETE' = 'GET', school?: string, recordId?: string): Promise<Favorites> {
  const response = await http.request<{ success: boolean; data: Favorites; message?: string }>({
    url: `/favorites/source${school === undefined ? '' : recordId === undefined ? '/schools' : '/majors'}`,
    method, params: { school, recordId }, headers: { Authorization: `Bearer ${token}` },
  })
  if (!response.data.success) throw new Error(response.data.message || '收藏请求失败，请重试。')
  return response.data.data
}
