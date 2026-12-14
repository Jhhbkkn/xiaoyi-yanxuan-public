import { computed, onScopeDispose, ref } from 'vue'

export function useEmailCodeCooldown() {
  const deadline = ref(0)
  const now = ref(Date.now())
  let timer: ReturnType<typeof setInterval> | undefined
  const remaining = computed(() => Math.max(0, Math.ceil((deadline.value - now.value) / 1000)))
  function start(seconds: number) {
    if (timer) clearInterval(timer)
    now.value = Date.now()
    deadline.value = now.value + Math.max(1, Math.min(300, Number(seconds) || 60)) * 1000
    timer = setInterval(() => {
      now.value = Date.now()
      if (remaining.value === 0 && timer) { clearInterval(timer); timer = undefined }
    }, 500)
  }
  onScopeDispose(() => { if (timer) clearInterval(timer) })
  return { remaining, start }
}
