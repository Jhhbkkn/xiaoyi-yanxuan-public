import { computed, reactive, watch } from 'vue'
import { auth } from '@/stores/auth'
import { getProfile, putProfile, importLocalProfile, profileError, type Profile } from '@/api/modules/profile'

export type { Profile } from '@/api/modules/profile'

export const presetAvatars = [
  { id: 'bunny-cap', label: '学士兔' }, { id: 'book', label: '开心书本' },
  { id: 'star', label: '星星' }, { id: 'flower', label: '小花' },
  { id: 'bunny', label: '蝴蝶结兔' }, { id: 'rabbit-bow', label: '俏皮兔' },
  { id: 'laptop', label: '学士电脑' }, { id: 'milk-tea', label: '奶茶' },
  { id: 'reading', label: '读书学士' },
] as const
export const profileState = reactive({
  value: null as Profile | null, loading: false, saving: false,
  error: '', migrationError: '', notice: '',
})
const legacyKey = (id: number) => `xiaoyi-local-profile-${id}`
let generation = 0
let loadedLegacy = false

function readLegacy(id: number): Record<string, unknown> | null {
  const raw = localStorage.getItem(legacyKey(id))
  if (!raw) return null
  const data: unknown = JSON.parse(raw)
  if (!data || typeof data !== 'object' || Array.isArray(data)) throw new Error('本机旧资料格式异常，已保留原始资料。')
  return data as Record<string, unknown>
}

function legacyProfile(legacy: Record<string, unknown>, defaults: Profile): Profile {
  const data = { ...defaults }
  for (const name of Object.keys(defaults) as (keyof Profile)[]) {
    if (name === 'targetMajor' || name === 'targetRegion' || name === 'targetSchool') {
      const value = legacy[name]
      data[name] = Array.isArray(value) ? value.filter((item): item is string => typeof item === 'string').map(item => item.trim()).filter(Boolean)
        : typeof value === 'string' ? value.split(/[、,，;；]/).map(item => item.trim()).filter(Boolean) : []
    } else if (typeof legacy[name] === 'string') data[name] = legacy[name].trim()
  }
  if (!presetAvatars.some(a => a.id === data.fallbackAvatar)) data.fallbackAvatar = defaults.fallbackAvatar
  if (!['auto', 'text', ...presetAvatars.map(a => a.id)].includes(data.avatar)) data.avatar = 'auto'
  if (data.identity === '应届毕业生') data.identity = legacy.grade === '已毕业' ? '已毕业' : '在校生'
  if (data.identity === '其他') data.identity = ''
  if (data.applyType === '学术型硕士') data.applyType = '学硕'
  if (data.applyType === '专业型硕士') data.applyType = '专硕'
  if (data.applyType === '暂未确定') data.applyType = ''
  if (data.studyMode === '暂未确定') data.studyMode = ''
  if (data.identity === '往届生') data.identity = '已毕业'
  if (data.identity === '在职备考') data.identity = '在职'
  if (data.educationType === '成人本科') data.educationType = '成人教育本科'
  if (data.educationType === '开放大学') data.educationType = '其他'
  if (!['本科', '硕士研究生', '博士研究生'].includes(data.degree)) data.educationType = ''
  data.graduation = data.graduation.replace(/年$/, '')
  data.examYear = data.examYear.replace(/年$/, '')
  return data
}

function finishMigration(id: number, legacy: Record<string, unknown>, profile: Profile) {
  // An old age has no reliable timestamp. Keep it until the user supplies a birth year.
  if (!profile.birthYear && typeof legacy.age === 'string' && legacy.age.trim()) {
    profileState.notice = `旧资料中的年龄为 ${legacy.age.trim()} 岁，请在个人资料中核对并补充出生年份。`
    try { localStorage.setItem(legacyKey(id), JSON.stringify({ ...legacy, __profileImported: true })) }
    catch { /* Keep the original when browser storage cannot be updated. */ }
    return
  }
  try { localStorage.removeItem(legacyKey(id)) }
  catch { profileState.notice = '资料已保存到账号；此浏览器暂时无法清理旧资料。' }
}

export async function loadProfile() {
  const id = auth.user?.id
  const token = auth.token
  const current = ++generation
  loadedLegacy = false
  profileState.value = null
  profileState.loading = !!id
  profileState.saving = false
  profileState.error = ''; profileState.migrationError = ''; profileState.notice = ''
  if (!id) return
  const active = () => current === generation && auth.user?.id === id && auth.token === token
  try {
    const remote = await getProfile(token)
    if (!active()) return
    profileState.value = remote.profile
    let draft: Profile | null = null
    try {
      const legacy = readLegacy(id)
      if (legacy && !remote.saved) {
        draft = legacyProfile(legacy, remote.profile)
        const imported = await importLocalProfile(token, draft)
        if (!active()) return
        profileState.value = imported.profile
        if (imported.imported) {
          loadedLegacy = true
          profileState.notice = '此设备的旧资料已同步到账号。'
          finishMigration(id, legacy, imported.profile)
        } else {
          profileState.notice = '已加载账号资料；此设备的旧资料已保留，未覆盖账号内容。'
        }
      } else if (legacy?.__profileImported === true) {
        loadedLegacy = true
        finishMigration(id, legacy, remote.profile)
      } else if (legacy) {
        profileState.notice = '已加载账号资料；此设备的旧资料已保留，未覆盖账号内容。'
      }
    } catch (error) {
      if (active()) {
        if (draft) { profileState.value = draft; loadedLegacy = true }
        profileState.migrationError = `旧资料暂未同步，原始资料已保留。${profileError(error)} 可重试同步或核对后保存。`
      }
    }
  } catch (error) {
    if (active()) profileState.error = profileError(error)
  } finally {
    if (active()) profileState.loading = false
  }
}

export async function saveProfile(data: Profile): Promise<boolean> {
  const id = auth.user?.id
  const token = auth.token
  const current = generation
  if (!id || profileState.loading || profileState.saving) return false
  const active = () => current === generation && auth.user?.id === id && auth.token === token
  profileState.saving = true
  profileState.error = ''
  try {
    const result = await putProfile(token, data)
    if (!active()) return false
    profileState.value = result.profile
    profileState.notice = '资料已保存到账号。'
    // Only clear local data that was actually imported or shown as an editable draft.
    if (loadedLegacy) {
      try {
        const legacy = readLegacy(id)
        if (legacy) finishMigration(id, legacy, result.profile)
      } catch { /* The account save succeeds even if browser storage is unavailable. */ }
    }
    if (loadedLegacy) profileState.migrationError = ''
    return true
  } catch (error) {
    if (active()) profileState.error = profileError(error)
    return false
  } finally {
    if (active()) profileState.saving = false
  }
}

watch(() => auth.user?.id, () => { void loadProfile() }, { immediate: true, flush: 'sync' })
export const avatarInfo = computed(() => {
  const p = profileState.value
  if (!p) return { text: '', src: '' }
  const name = p.nickname.trim()
  if ((p.avatar === 'auto' || p.avatar === 'text') && name) return { text: Array.from(name).slice(-2).join(''), src: '' }
  const id = p.avatar === 'auto' || p.avatar === 'text' ? p.fallbackAvatar : p.avatar
  return { text: '', src: `/brand/profile/avatars/${id}.png` }
})
