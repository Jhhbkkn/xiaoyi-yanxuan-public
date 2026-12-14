import { computed, ref, watch } from 'vue'
import { defineStore } from 'pinia'
import { accountApi, type SecurityStatus } from '@/api/modules/operations'
import { auth } from '@/stores/auth'

const dismissalKey = (id: number) => `xiaoyi-email-reminder-v1:${id}`

export const useEmailReminderStore = defineStore('email-reminder', () => {
  const status = ref<SecurityStatus | null>(null)
  const loading = ref(false)
  const error = ref('')
  const dismissed = ref(false)
  const sessionDismissals = new Set<number>()
  let generation = 0
  let pending: Promise<void> | undefined

  const needsVerification = computed(() => !!auth.user && !!status.value
    && (!status.value.email || !status.value.emailVerified))
  const shouldPrompt = computed(() => needsVerification.value && !dismissed.value)

  function wasDismissed(id: number) {
    if (sessionDismissals.has(id)) return true
    try { return localStorage.getItem(dismissalKey(id)) === 'later' }
    catch { return false }
  }

  function dismiss() {
    const id = auth.user?.id
    if (id === undefined) return
    dismissed.value = true
    sessionDismissals.add(id)
    try { localStorage.setItem(dismissalKey(id), 'later') } catch { /* Still dismiss for this app session. */ }
  }

  function refresh(): Promise<void> {
    if (!auth.user || !auth.token) return Promise.resolve()
    if (pending) return pending
    const current = generation
    loading.value = true
    error.value = ''
    pending = (async () => {
      try {
        const result = await accountApi<SecurityStatus>('account/security')
        if (current === generation) status.value = result
      } catch {
        if (current === generation) {
          status.value = null
          error.value = '暂时无法读取邮箱状态，请稍后重试。'
        }
      } finally {
        if (current === generation) { loading.value = false; pending = undefined }
      }
    })()
    return pending
  }

  watch([() => auth.user?.id, () => auth.token], ([id, token]) => {
    generation++
    status.value = null
    loading.value = false
    error.value = ''
    pending = undefined
    dismissed.value = id !== undefined && wasDismissed(id)
    if (id !== undefined && token) void refresh()
  }, { immediate: true, flush: 'sync' })

  return { status, loading, error, dismissed, needsVerification, shouldPrompt, dismiss, refresh }
})
