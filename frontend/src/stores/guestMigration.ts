import { defineStore } from 'pinia'
import { computed, ref, watch } from 'vue'
import { auth } from './auth'
import { useComparisonStore } from './comparison'
import { useSelectionSchemesStore, selectionGuestCount } from './selectionSchemes'
import { useBrowsingStore, browsingGuestCount } from './browsing'
import { COMPARISON_GUEST_KEY, GUEST_ASKED_KEY, GUEST_CLAIMED_KEY } from './workspaceKeys'

export type MigrationCategory = 'comparison' | 'selection' | 'browsing'

function comparisonGuestCount() {
  try {
    const data = JSON.parse(localStorage.getItem(COMPARISON_GUEST_KEY) || 'null')
    if (!data || typeof data !== 'object') return 0
    const selected = Array.isArray(data.selected) ? data.selected.length : 0
    const schemes = Array.isArray(data.schemes) ? data.schemes.length : 0
    return selected + schemes
  } catch { return 0 }
}
function readClaims(): Partial<Record<MigrationCategory, number>> {
  try {
    const value = JSON.parse(localStorage.getItem(GUEST_CLAIMED_KEY) || '{}')
    return value && typeof value === 'object' ? value : {}
  } catch { return {} }
}
function writeClaims(claims: Partial<Record<MigrationCategory, number>>) {
  try { localStorage.setItem(GUEST_CLAIMED_KEY, JSON.stringify(claims)) } catch { /* claim is best-effort */ }
}

export const useGuestMigrationStore = defineStore('guest-migration', () => {
  const open = ref(false)
  const busy = ref(false)
  const notice = ref('')
  const counts = ref<Record<MigrationCategory, number>>({ comparison: 0, selection: 0, browsing: 0 })
  const decisions = ref<Record<MigrationCategory, boolean>>({ comparison: true, selection: true, browsing: true })

  const categories = computed(() => ([
    { key: 'comparison' as const, label: '对比条目与对比方案', count: counts.value.comparison },
    { key: 'selection' as const, label: '择校方案', count: counts.value.selection },
    { key: 'browsing' as const, label: '浏览记录', count: counts.value.browsing },
  ]).filter(item => item.count > 0))
  const available = computed(() => categories.value.length > 0)
  const signedIn = computed(() => !!auth.user)

  function inspect() {
    const claims = readClaims()
    counts.value = {
      comparison: claims.comparison ? 0 : comparisonGuestCount(),
      selection: claims.selection ? 0 : selectionGuestCount(),
      browsing: claims.browsing ? 0 : browsingGuestCount(),
    }
    decisions.value = {
      comparison: counts.value.comparison > 0,
      selection: counts.value.selection > 0,
      browsing: counts.value.browsing > 0,
    }
  }
  function markAsked() {
    if (!auth.user) return
    try { localStorage.setItem(GUEST_ASKED_KEY(auth.user.id), new Date().toISOString()) } catch { /* ignore */ }
  }
  function maybeAsk() {
    notice.value = ''
    inspect()
    if (!signedIn.value || !available.value || !auth.user) return
    try { if (localStorage.getItem(GUEST_ASKED_KEY(auth.user.id))) return } catch { return }
    open.value = true
  }
  function manual() {
    inspect()
    notice.value = ''
    open.value = true
  }
  function skip() {
    markAsked()
    open.value = false
  }
  async function importSelected() {
    if (!signedIn.value || busy.value) return
    busy.value = true
    const id=auth.user!.id,token=auth.token
    const active=()=>auth.user?.id===id&&auth.token===token
    const choices={...decisions.value}
    const claims = readClaims()
    const failed: string[] = []
    const imported: string[] = []
    try {
      if (choices.comparison && counts.value.comparison > 0) {
        const result = await useComparisonStore().importGuestComparison()
        if(!active())return
        if (result === 'imported') { claims.comparison = id; imported.push('对比数据') }
        else if (result !== 'empty') failed.push('对比数据')
      }
      if (choices.selection && counts.value.selection > 0) {
        const result = await useSelectionSchemesStore().importGuestSchemes()
        if(!active())return
        if (result === 'imported') { claims.selection = id; imported.push('择校方案') }
        else if (result !== 'empty') failed.push('择校方案')
      }
      if (choices.browsing && counts.value.browsing > 0) {
        const result = await useBrowsingStore().importGuestBrowsing()
        if(!active())return
        if (result === 'imported') { claims.browsing = id; imported.push('浏览记录') }
        else if (result !== 'empty') failed.push('浏览记录')
      }
      if(!active())return
      writeClaims(claims)
      markAsked()
      notice.value = [imported.length ? `已迁移：${imported.join('、')}。` : '', failed.length ? `${failed.join('、')}未能核对一致，原数据仍保留在本机。` : ''].filter(Boolean).join(' ')
      open.value = failed.length>0
    } finally {
      busy.value = false
      if(active())inspect()
    }
  }

  watch(() => auth.user?.id, () => { open.value = false; notice.value = ''; maybeAsk() }, { immediate: true, flush: 'post' })

  return {
    open, busy, notice, counts, decisions, categories, available, signedIn,
    maybeAsk, manual, skip, importSelected, inspect,
  }
})
