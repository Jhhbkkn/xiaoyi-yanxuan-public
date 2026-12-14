import { auth, logout } from '@/stores/auth'
export async function accountApi<T>(path: string, body?: unknown, method?: string): Promise<T> {
  const token = auth.token
  const response = await fetch(`/api/${path}`, { method: method || (body === undefined ? 'GET' : 'POST'), headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}) }, ...(body === undefined ? {} : { body: JSON.stringify(body) }) })
  const result = await response.json().catch(() => ({})) as { success?: boolean; data?: T; message?: string }
  if (!response.ok || !result.success) { if (response.status === 401 && auth.token === token) logout(); throw new Error(result.message || '请求未完成，请稍后重试。') }
  if (token && auth.token !== token) throw new Error('登录账号已变化，请重新操作。')
  return result.data as T
}
export interface SecurityStatus { email: string | null; emailVerified: boolean; mailReady: boolean }
export interface Page<T> { page: number; total: number; records: T[] }
export interface Feedback { id: number; user_id: number; category: string; content_text: string; page_path: string; status_text: string; reply_text: string; created_at: string; updated_at: string }
export const feedbackLabels: Record<string, string> = { DATA: '资料纠错', BUG: '使用问题', SUGGESTION: '功能建议', OTHER: '其他', OPEN: '待处理', IN_PROGRESS: '处理中', RESOLVED: '已处理' }
export interface EmailCodeDispatch { notice: string; expiresIn: number; resendAfter: number }
