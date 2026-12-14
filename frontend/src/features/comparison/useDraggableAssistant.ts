import { computed, onBeforeUnmount, onMounted, ref, type CSSProperties, type Ref } from 'vue'

export function useDraggableAssistant(launcher: Ref<HTMLButtonElement | undefined>, open: () => void, anchor?: () => HTMLElement | null) {
  const position = ref<{ x: number; y: number; width: number }>()
  const dragging = ref(false)
  let gesture: { id: number; x: number; y: number; left: number; top: number; width: number; height: number } | undefined
  let suppressClick = false
  const gap = 8

  function clamp(x: number, y: number, width: number, height: number) {
    return {
      x: Math.max(gap, Math.min(x, window.innerWidth - width - gap)),
      y: Math.max(gap, Math.min(y, window.innerHeight - height - gap)),
      width,
    }
  }
  const launcherStyle = computed<CSSProperties>(() => position.value ? {
    position: 'fixed', left: `${position.value.x}px`, top: `${position.value.y}px`,
    right: 'auto', bottom: 'auto', width: `${position.value.width}px`, margin: 0, zIndex: 25,
  } : {})

  function pointerDown(event: PointerEvent) {
    if (!event.isPrimary || event.button !== 0 || !launcher.value) return
    const rect = launcher.value.getBoundingClientRect()
    suppressClick = false
    gesture = { id: event.pointerId, x: event.clientX, y: event.clientY, left: rect.left, top: rect.top, width: rect.width, height: rect.height }
    launcher.value.setPointerCapture(event.pointerId)
  }
  function pointerMove(event: PointerEvent) {
    if (!gesture || event.pointerId !== gesture.id) return
    const dx = event.clientX - gesture.x
    const dy = event.clientY - gesture.y
    if (!dragging.value && Math.hypot(dx, dy) < 6) return
    dragging.value = true
    suppressClick = true
    position.value = clamp(gesture.left + dx, gesture.top + dy, gesture.width, gesture.height)
  }
  function pointerEnd(event: PointerEvent) {
    if (!gesture || event.pointerId !== gesture.id) return
    gesture = undefined
    dragging.value = false
    if (launcher.value?.hasPointerCapture(event.pointerId)) launcher.value.releasePointerCapture(event.pointerId)
  }
  function click(event: MouseEvent) {
    // A pointer drag also emits a click on release; keyboard activation still opens the assistant.
    if (suppressClick && event.detail > 0) { suppressClick = false; return }
    open()
  }
  function resize() {
    if (!position.value || !launcher.value) return
    const width = Math.min(position.value.width, window.innerWidth - gap * 2)
    const rect = launcher.value.getBoundingClientRect()
    position.value = clamp(position.value.x, position.value.y, width, rect.height)
  }
  onMounted(() => {
    if (launcher.value) {
      const rect = launcher.value.getBoundingClientRect()
      const analysisTop = (anchor?.() ?? launcher.value.parentElement)?.getBoundingClientRect().top ?? 0
      const top = window.innerWidth <= 800 ? window.innerHeight - rect.height - 24 : Math.max(window.innerHeight * 0.42, analysisTop + 100)
      position.value = clamp(rect.left, top, rect.width, rect.height)
    }
    window.addEventListener('resize', resize)
  })
  onBeforeUnmount(() => window.removeEventListener('resize', resize))
  return { launcherStyle, dragging, pointerDown, pointerMove, pointerEnd, click }
}
