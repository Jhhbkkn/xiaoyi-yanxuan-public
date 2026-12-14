import { http, type ApiError } from '../http'

export interface Profile {
  nickname: string; motto: string; gender: string; birthYear: string; avatar: string; fallbackAvatar: string;
  school: string; major: string; identity: string; degree: string; educationType: string; graduation: string;
  examYear: string; applyType: string; studyMode: string; targetMajor: string[]; targetRegion: string[]; targetSchool: string[];
}
export interface ProfileResponse { saved: boolean; profile: Profile; imported: boolean }
interface ApiResponse<T> { success: boolean; data: T; message?: string }

async function request(token: string, method: 'GET' | 'PUT' | 'POST', data?: Profile): Promise<ProfileResponse> {
  const response = await http.request<ApiResponse<ProfileResponse>>({
    url: method === 'POST' ? '/profile/import-local' : '/profile', method, data,
    headers: { Authorization: `Bearer ${token}` },
  })
  if (!response.data.success) throw new Error(response.data.message || '资料请求失败，请重试。')
  return response.data.data
}

export const getProfile = (token: string) => request(token, 'GET')
export const putProfile = (token: string, data: Profile) => request(token, 'PUT', data)
export const importLocalProfile = (token: string, data: Profile) => request(token, 'POST', data)
export function profileError(error: unknown): string {
  const detail = error as Partial<ApiError> | null
  if (detail?.status === 401) return '登录已过期，请重新登录后重试。'
  return detail?.message || '暂时无法连接服务，请稍后重试。'
}
