import { staticDemo } from '../staticDemo'
import { http } from '../http'

export interface AssistantRecord { recordId: string; school: string; college: string; campus: string; dataYear: number | null; planYear: number | null }
export interface AssistantPayload {
  scope: 'comparison' | 'selection'; step: number; question: string; records: AssistantRecord[]; targetYear: number | null;
  study: Record<string, string | number | string[]>; history: { question: string; answer: string; context?: string }[]; candidateCount?: number;
  confirmedYears?: Record<string, number[]>;
}
export interface AssistantStatus { ready: boolean; provider: string; model: string; loginRequired: boolean }
export interface AssistantEvidence extends AssistantRecord {
  majorName: string; snapshotSha256: string; admissionYears?: number[]; planYears?: number[]; missingAdmissionYears?: number[]
}
export interface AssistantReply {
  answer: string; provider: string; model: string; inputTokens: number; outputTokens: number; truncated: boolean;
  retrievedAt: string; evidence: AssistantEvidence[]; warnings: string[];
}
interface Envelope<T> { success: boolean; data: T; message?: string }
export async function getAssistantStatus(): Promise<AssistantStatus> {
  if (staticDemo) return { ready: false, provider: '', model: '', loginRequired: false }
  const { data } = await http.get<Envelope<AssistantStatus>>('/assistant/status')
  if (!data.success) throw new Error(data.message || '无法读取 AI 服务状态。')
  return data.data
}
export async function postAssistant(token: string, payload: AssistantPayload, signal: AbortSignal): Promise<AssistantReply> {
  const { data } = await http.post<Envelope<AssistantReply>>('/assistant/chat', payload, {
    headers: { Authorization: `Bearer ${token}` }, timeout: 90_000, signal,
  })
  if (!data.success) throw new Error(data.message || 'AI 回答未完成。')
  return data.data
}
