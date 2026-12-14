import { defineStore } from 'pinia'
import { ref, watch } from 'vue'
import { auth } from './auth'
import { getAssistantStatus, postAssistant, type AssistantPayload, type AssistantReply, type AssistantStatus } from '../api/modules/assistant'

export type AssistantScope = 'selection' | 'comparison'
export interface AssistantMessage {
  id: string; question: string; answer: string; context: string; contextKey: string; createdAt: string;
  mode?: 'ai' | 'rules'; state?: 'pending' | 'done' | 'error'; reason?: string; reply?: AssistantReply;
}
type Sessions = Record<AssistantScope, AssistantMessage[]>
const emptySessions = (): Sessions => ({ selection: [], comparison: [] })
const storedYears = (value: unknown): number[] | undefined => Array.isArray(value) ? [...new Set(value.filter((y): y is number => Number.isInteger(y) && y >= 2000 && y <= 2099))].sort((a,b)=>a-b) : undefined

// Every entry point for a page reads and writes this one conversation.
export const useAssistantStore = defineStore('xiaoyi-assistant', () => {
  const sessions = ref<Sessions>(emptySessions())
  const storageNotice = ref('')
  const status = ref<AssistantStatus | null>(null)
  const statusError = ref('')
  const busy = ref(false)
  let controller: AbortController | null = null
  let version = 0
  let restoring = false
  const key = () => `xiaoyi-assistant-v1-${auth.user?.id ?? 'guest'}`
  watch(() => auth.user?.id, () => {
    ++version; controller?.abort(); controller = null; busy.value = false
    restoring = true
    sessions.value = emptySessions(); storageNotice.value = ''
    try {
      const saved = JSON.parse(sessionStorage.getItem(key()) || '{}')
      for (const scope of ['selection', 'comparison'] as const) {
        if (Array.isArray(saved?.[scope])) sessions.value[scope] = saved[scope].filter((m: unknown): m is AssistantMessage => !!m && typeof m === 'object' && ['id', 'question', 'answer', 'context', 'contextKey', 'createdAt'].every(k => typeof (m as Record<string, unknown>)[k] === 'string')).slice(-40).map((m: AssistantMessage) => ({ id: m.id.slice(0,100), question: m.question.slice(0,500), answer: m.answer.slice(0,12000), context: m.context.slice(0,500), contextKey: m.contextKey.slice(0,10000), createdAt: m.createdAt.slice(0,50) }))
      }
      // Pending requests cannot survive a refresh. Never present them as a successful AI reply.
      for (const scope of ['selection', 'comparison'] as const) {
        const raw = saved?.[scope]
        sessions.value[scope].forEach(message => {
          const original = Array.isArray(raw) ? raw.find((m: AssistantMessage) => m?.id === message.id) : undefined
          message.mode = original?.mode === 'ai' ? 'ai' : 'rules'
          message.state = original?.state === 'pending' || original?.state === 'error' ? 'error' : 'done'
          if (original?.state === 'pending') message.answer = '此前请求未完成，可能已产生调用费用；需要时可重新提问。'
          if (typeof original?.reason === 'string') message.reason = original.reason.slice(0,200)
          const reply = original?.reply as AssistantReply | undefined
          if (reply && typeof reply.model === 'string' && Array.isArray(reply.evidence) && Array.isArray(reply.warnings)) {
            message.reply = { answer: message.answer, provider: 'DeepSeek', model: reply.model.slice(0,100),
              inputTokens: Math.max(0,Number(reply.inputTokens) || 0), outputTokens: Math.max(0,Number(reply.outputTokens) || 0),
              truncated: !!reply.truncated, retrievedAt: String(reply.retrievedAt || '').slice(0,50),
              evidence: reply.evidence.slice(0,4).filter(e => e && typeof e.recordId === 'string' && typeof e.school === 'string' && typeof e.college === 'string').map(e => ({ recordId: e.recordId.slice(0,64), school: e.school.slice(0,100), college: e.college.slice(0,200), campus: String(e.campus || '').slice(0,100), majorName: String(e.majorName || '').slice(0,200), dataYear: Number.isInteger(e.dataYear) ? e.dataYear : null, planYear: Number.isInteger(e.planYear) ? e.planYear : null, snapshotSha256: String(e.snapshotSha256 || '').slice(0,64), admissionYears: storedYears(e.admissionYears), planYears: storedYears(e.planYears), missingAdmissionYears: storedYears(e.missingAdmissionYears) })),
              warnings: reply.warnings.filter(w => typeof w === 'string').slice(0,12).map(w => w.slice(0,500)) }
          }
        })
      }
    } catch { storageNotice.value = '此前对话未能恢复，可以开始新的提问。' }
    restoring = false
  }, { immediate: true, flush: 'sync' })
  watch(sessions, () => {
    if (restoring) return
    try { sessionStorage.setItem(key(), JSON.stringify(sessions.value)); storageNotice.value = '' }
    catch { storageNotice.value = '当前对话仅在本页保留，浏览器暂时无法保存记录。' }
  }, { deep: true, flush: 'sync' })
  async function refreshStatus() {
    try { status.value = await getAssistantStatus(); statusError.value = '' }
    catch { status.value = null; statusError.value = '暂时无法读取 AI 服务状态。' }
  }
  async function ask(scope: AssistantScope, question: string, context: string, contextKey: string, resolve: (question: string, history: AssistantMessage[]) => string, payload?: AssistantPayload | null) {
    const value = question.trim().slice(0,500)
    if (!value || busy.value) return false
    const currentVersion = version
    busy.value = true
    if (payload && !status.value) await refreshStatus()
    if (currentVersion !== version) return false
    const ai = !!(payload && status.value?.ready && auth.token)
    const message: AssistantMessage = { id: crypto.randomUUID(), question: value, answer: '', context, contextKey,
      createdAt: new Date().toISOString(), mode: ai ? 'ai' : 'rules', state: ai ? 'pending' : 'done' }
    if (!ai) {
      message.reason = !payload ? '当前方案／页面规则解读' : !status.value?.ready ? statusError.value || 'DeepSeek 尚未启用，当前为规则解读' : '登录后可使用 DeepSeek，当前为规则解读'
      message.answer = resolve(value, sessions.value[scope])
    }
    sessions.value[scope] = [...sessions.value[scope], message].slice(-40)
    if (!ai || !payload) { busy.value = false; return true }
    const requestController = new AbortController(); controller = requestController
    const update = (values: Partial<AssistantMessage>) => {
      if (currentVersion !== version) return
      const item = sessions.value[scope].find(item => item.id === message.id)
      if (item) Object.assign(item,values)
    }
    try {
      const reply = await postAssistant(auth.token, { ...payload, question: value }, requestController.signal)
      update({ answer: reply.answer, reply, state: 'done' })
    } catch (error) {
      const detail = error as { status?: number; message?: string }
      const text = detail.status === 401 ? '登录已过期，请重新登录后提问。' : detail.message || 'AI 请求未完成，请稍后重试。'
      update({ answer: text, state: 'error' })
    } finally {
      if (currentVersion === version) { busy.value = false; controller = null }
    }
    return true
  }
  function clear(scope: AssistantScope) { sessions.value[scope] = [] }
  return { sessions, storageNotice, status, statusError, busy, refreshStatus, ask, clear }
})
