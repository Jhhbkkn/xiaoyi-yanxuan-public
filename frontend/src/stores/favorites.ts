import { computed, ref, watch } from 'vue'
import { defineStore } from 'pinia'
import { auth } from './auth'
import { favoriteRequest, type FavoriteMajor, type Favorites } from '@/api/modules/favorites'
import { profileError } from '@/api/modules/profile'

export type { FavoriteMajor } from '@/api/modules/favorites'
const schoolKey = 'xiaoyi-preview-favorite-schools'
const majorKey = 'xiaoyi-preview-favorite-majors'
function legacyFavorites(): Favorites {
  const schools: unknown = JSON.parse(localStorage.getItem(schoolKey) || '[]')
  const majors: unknown = JSON.parse(localStorage.getItem(majorKey) || '[]')
  return {
    schools: Array.isArray(schools) ? schools.filter((s): s is string => typeof s === 'string' && !!s.trim()) : [],
    majors: Array.isArray(majors) ? majors.filter((m): m is FavoriteMajor => !!m && typeof m.school === 'string' && typeof m.id === 'string' && typeof m.name === 'string') : [],
  }
}
export const useFavoritesStore = defineStore('account-favorites', () => {
  const schools = ref<string[]>([])
  const majors = ref<FavoriteMajor[]>([])
  const loading = ref(false)
  const saving = ref(false)
  const loaded = ref(false)
  const error = ref('')
  const notice = ref('')
  const legacyLabels = ref<string[]>([])
  const legacyCount = computed(() => legacyLabels.value.length)
  let generation = 0
  const signedIn = computed(() => !!auth.user && !!auth.token)
  const busy = computed(() => loading.value || saving.value)
  function apply(data: Favorites) { schools.value = data.schools; majors.value = data.majors }
  function session() {
    const id = auth.user?.id, token = auth.token, current = generation
    return { token, active: () => id === auth.user?.id && token === auth.token && current === generation }
  }
  async function load() {
    if (!signedIn.value || busy.value) return
    const current = session()
    loading.value = true; error.value = ''
    try {
      const data = await favoriteRequest(current.token)
      if (current.active()) { apply(data); loaded.value = true }
    } catch (e) { if (current.active()) error.value = profileError(e) }
    finally { if (current.active()) loading.value = false }
  }
  async function toggleTarget(school: string, recordId?: string) {
    if (!signedIn.value) { error.value = '请先登录，再收藏到你的账号。'; return false }
    if (busy.value) return false
    if (!loaded.value) { await load(); return false }
    const exists = recordId === undefined ? schools.value.includes(school)
      : majors.value.some(m => m.school === school && m.id === recordId)
    const current = session()
    saving.value = true; error.value = ''; notice.value = ''
    try {
      const data = await favoriteRequest(current.token, exists ? 'DELETE' : 'PUT', school, recordId)
      if (!current.active()) return false
      apply(data); notice.value = exists ? '已取消收藏。' : '已收藏到当前账号。'
      return true
    } catch (e) { if (current.active()) error.value = profileError(e); return false }
    finally { if (current.active()) saving.value = false }
  }
  async function importLegacy() {
    if (!signedIn.value || busy.value || !loaded.value) return
    const current = session()
    saving.value = true; error.value = ''; notice.value = ''
    let imported = 0, skipped = 0
    try {
      const legacy = legacyFavorites()
      const targets = [...legacy.schools.map(school => ({ school, id: undefined as string | undefined })), ...legacy.majors]
      for (const target of targets) {
        if (!current.active()) return
        try {
          const data = await favoriteRequest(current.token, 'PUT', target.school, target.id)
          if (!current.active()) return
          apply(data); imported++
        } catch (e) {
          if ((e as { status?: number })?.status === 404) { skipped++; continue }
          throw e
        }
      }
      if (current.active()) notice.value = `已同步 ${imported} 条旧收藏${skipped ? `，${skipped} 条资料已失效，未导入` : ''}。本机原记录仍保留。`
    } catch (e) {
      if (current.active()) error.value = `已同步 ${imported} 条，其余尚未完成。${profileError(e)} 原记录仍保留，可重试。`
    } finally { if (current.active()) saving.value = false }
  }
  watch(() => [auth.user?.id, auth.token] as const, () => {
    generation++
    apply({ schools: [], majors: [] }); loading.value = false; saving.value = false; loaded.value = false
    error.value = ''; notice.value = ''; legacyLabels.value = []
    if (signedIn.value) {
      try { const legacy = legacyFavorites(); legacyLabels.value = [...legacy.schools, ...legacy.majors.map(m => `${m.school} · ${m.name} · ${m.id}`)] }
      catch { notice.value = '本机旧收藏暂时无法读取，原记录仍保留。' }
      void load()
    }
  }, { immediate: true, flush: 'sync' })
  return { schools, majors, loading, saving, loaded, busy, signedIn, error, notice, legacyCount, legacyLabels,
    load, importLegacy, toggle: (school: string) => toggleTarget(school),
    toggleMajor: (major: FavoriteMajor) => toggleTarget(major.school, major.id) }
})
