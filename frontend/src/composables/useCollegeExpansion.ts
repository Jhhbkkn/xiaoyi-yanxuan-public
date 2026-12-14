import { nextTick, onBeforeUnmount, ref, watch, type Ref } from 'vue'
import type { PreviewMajor, PreviewSchool } from '@/api/preview'

/** Choose the leading colleges whose expanded height is nearest the available space. */
export function defaultCollegeCount(collapsedHeight: number, extraHeights: number[], targetHeight: number): number {
  if (!extraHeights.length) return 0
  let height = collapsedHeight
  let closest = 1
  let distance = Infinity
  for (let index = 0; index < extraHeights.length; index++) {
    height += extraHeights[index]!
    const difference = Math.abs(height - targetHeight)
    if (difference < distance) {
      closest = index + 1
      distance = difference
    }
  }
  return closest
}

export function useCollegeExpansion(
  school: Ref<PreviewSchool | null>, selected: Ref<PreviewMajor | null>,
  collegeList: Ref<HTMLElement | null>, contentPanel: Ref<HTMLElement | null>,
) {
  const expandedColleges = ref(new Set<number>([0]))
  const sidebarHeight = ref<string>()
  let manuallyAdjusted = false
  let frame = 0
  let disposed = false

  function keepSelectedCollegeOpen() {
    const index = school.value?.colleges.findIndex(college => college.majors.some(major => major.id === selected.value?.id)) ?? -1
    if (index >= 0 && !expandedColleges.value.has(index)) {
      expandedColleges.value = new Set([...expandedColleges.value, index])
    }
  }

  function syncLayout() {
    const list = collegeList.value
    const panel = contentPanel.value
    if (!list || !panel || !school.value) return
    const desktop = window.matchMedia('(min-width: 701px)').matches
    const targetHeight = desktop ? panel.getBoundingClientRect().height : 320
    if (targetHeight <= 0) return
    sidebarHeight.value = desktop ? `${Math.ceil(targetHeight)}px` : undefined
    // A manual choice lasts until the user opens another school.
    if (manuallyAdjusted) return
    const groups = Array.from(list.querySelectorAll<HTMLDetailsElement>(':scope > .college-group'))
    if (!groups.length) return
    const previous = groups.map(group => group.open)
    // Measure in one frame, then restore before paint; native toggle events do not change user state.
    groups.forEach(group => { group.open = false })
    const closedHeights = groups.map(group => group.getBoundingClientRect().height)
    const style = getComputedStyle(list)
    const collapsedHeight = groups[0]!.getBoundingClientRect().top - list.getBoundingClientRect().top
      + closedHeights.reduce((sum, height) => sum + height, 0)
      + parseFloat(style.paddingBottom) + parseFloat(style.borderBottomWidth)
    groups.forEach(group => { group.open = true })
    const extraHeights = groups.map((group, index) => group.getBoundingClientRect().height - closedHeights[index]!)
    groups.forEach((group, index) => { group.open = previous[index]! })
    const count = defaultCollegeCount(collapsedHeight, extraHeights, targetHeight)
    expandedColleges.value = new Set(Array.from({ length: count }, (_, index) => index))
    keepSelectedCollegeOpen()
  }

  function scheduleLayout() {
    if (disposed) return
    cancelAnimationFrame(frame)
    frame = requestAnimationFrame(syncLayout)
  }

  function toggleCollege(index: number) {
    manuallyAdjusted = true
    const next = new Set(expandedColleges.value)
    if (next.has(index)) next.delete(index)
    else next.add(index)
    expandedColleges.value = next
  }

  watch(school, () => {
    manuallyAdjusted = false
    sidebarHeight.value = undefined
    expandedColleges.value = new Set([0])
    keepSelectedCollegeOpen()
    void nextTick(scheduleLayout)
  }, { flush: 'post' })
  watch(() => selected.value?.id, () => {
    keepSelectedCollegeOpen()
    void nextTick(scheduleLayout)
  }, { flush: 'post' })
  watch([collegeList, contentPanel], ([list, panel], _, onCleanup) => {
    if (!list || !panel) return
    let lastWidth = list.getBoundingClientRect().width
    const observer = new ResizeObserver(entries => {
      const width = list.getBoundingClientRect().width
      if (entries.some(entry => entry.target === panel) || width !== lastWidth) {
        lastWidth = width
        scheduleLayout()
      }
    })
    observer.observe(panel)
    observer.observe(list)
    window.addEventListener('resize', scheduleLayout)
    scheduleLayout()
    onCleanup(() => {
      observer.disconnect()
      window.removeEventListener('resize', scheduleLayout)
    })
  }, { flush: 'post' })
  void document.fonts?.ready.then(scheduleLayout)
  onBeforeUnmount(() => {
    disposed = true
    cancelAnimationFrame(frame)
  })
  return { expandedColleges, sidebarHeight, toggleCollege }
}
