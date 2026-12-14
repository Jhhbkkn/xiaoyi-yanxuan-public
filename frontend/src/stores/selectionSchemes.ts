import { defineStore } from 'pinia'
import { computed, ref, watch } from 'vue'
import { auth } from './auth'
import { normalizeForm, type SelectionForm } from '@/features/recommendation/form'
import type { SelectionPlan } from '@/features/recommendation/plan'
import {
  comparisonError, conflictPayload, createSelectionScheme, deleteSelectionScheme, listSelectionSchemes,
  updateSelectionScheme, type SelectionScheme,
} from '@/api/modules/selectionSchemes'
import { SELECTION_GUEST_KEY, SELECTION_MIGRATED_KEY, SELECTION_OWNED_KEY, preserveMigrationSource } from './workspaceKeys'

export interface SavedSelectionScheme {
  id: string
  createdAt: string
  form: SelectionForm
  count: number
  revision: number | null
  pending?: boolean
  error?: string
}
export interface SelectionConflict {
  type: 'REVISION_CONFLICT' | 'DELETED' | 'DATA_CHANGED'
  revision: number | null
  cloud: SelectionScheme | null
  reviewing: boolean
}
export type SelectionStatus = 'local' | 'pending' | 'saved' | 'error' | 'conflict'

const MAX_SCHEMES = 8
const sameForm = (a: unknown, b: unknown) => JSON.stringify(normalizeForm(a)) === JSON.stringify(normalizeForm(b))
const titleOf = (form: SelectionForm) => (form.targetMajor.join('、') || '择校条件').slice(0, 60)
const view = (scheme: SelectionScheme): SavedSelectionScheme => ({
  id: scheme.clientKey, createdAt: scheme.createdAt, form: normalizeForm(scheme.form),
  count: scheme.count, revision: scheme.revision,
})
function parseLocal(value: string | null): SavedSelectionScheme[] {
  try {
    const saved = JSON.parse(value || '[]')
    return Array.isArray(saved) ? saved.filter(s => s && typeof s.id === 'string'
      && typeof s.createdAt === 'string' && Number.isFinite(Date.parse(s.createdAt))
      && s.form && typeof s.form === 'object')
      .slice(0, MAX_SCHEMES)
      .map(s => ({ id: s.id.slice(0, 100), createdAt: s.createdAt, form: normalizeForm(s.form), count: Number.isInteger(s.count) && s.count >= 0 ? s.count : 0, revision: null })) : []
  } catch { return [] }
}
export const selectionGuestCount = () => parseLocal(localStorage.getItem(SELECTION_GUEST_KEY)).length

export const useSelectionSchemesStore = defineStore('selection-schemes', () => {
  const schemes = ref<SavedSelectionScheme[]>([])
  const notice = ref('')
  const error = ref('')
  const conflicts = ref<Record<string, SelectionConflict>>({})
  const loading = ref(false)
  const lastSyncedAt = ref<string | null>(null)
  let generation = 0
  let resetting=false
  const requests=new Map<string,Promise<void>>()
  const draftKey=(id:number)=>`xiaoyi-selection-draft-v1-${id}`
  function persist(){if(!auth.user||resetting)return;try{localStorage.setItem(draftKey(auth.user.id),JSON.stringify({schemes:schemes.value,conflicts:conflicts.value,lastSyncedAt:lastSyncedAt.value}))}catch{error.value='本机方案草稿保存失败，请勿关闭页面。'}}
  watch([schemes,conflicts,lastSyncedAt],persist,{deep:true,flush:'sync'})
  function restoreDraft(){if(!auth.user)return;try{const raw=JSON.parse(localStorage.getItem(draftKey(auth.user.id))||'null');if(raw){schemes.value=(raw.schemes||[]).map((item:SavedSelectionScheme)=>item.pending?{...item,pending:false,error:'上次保存未确认，请重试。'}:item);conflicts.value=raw.conflicts||{};lastSyncedAt.value=raw.lastSyncedAt||null}}catch{error.value='本机方案草稿无法读取，请保留原数据。'}}

  const signedIn = computed(() => !!auth.user)
  const status = computed<SelectionStatus>(() => {
    if (!signedIn.value) return 'local'
    if (Object.keys(conflicts.value).length) return 'conflict'
    if (schemes.value.some(item => item.pending)) return 'pending'
    if (error.value) return 'error'
    if (schemes.value.some(item => item.error)) return 'error'
    return 'saved'
  })
  const statusText = computed(() => ({
    local: '仅存本机', pending: '等待同步', saved: '已保存到账号', error: '同步失败，可重试', conflict: '存在冲突，尚未同步',
  })[status.value])
  function session() {
    const id = auth.user?.id, token = auth.token, current = generation
    return { token: token || '', active: () => id === auth.user?.id && token === auth.token && current === generation }
  }
  function loadGuest() {
    schemes.value = parseLocal(localStorage.getItem(SELECTION_GUEST_KEY))
    notice.value = ''; error.value = ''; conflicts.value = {}; lastSyncedAt.value = null
  }
  function reset() {
    resetting=true
    schemes.value = []; notice.value = ''; error.value = ''; conflicts.value = {}; lastSyncedAt.value = null
    resetting=false
  }
  async function loadAccount(current: ReturnType<typeof session>) {
    loading.value = true; error.value = ''
    try {
      const list = await listSelectionSchemes(current.token)
      if (!current.active()) return
      const drafts=schemes.value.filter(item=>item.pending||item.error||conflicts.value[item.id])
      schemes.value=list.map(view)
      for(const item of drafts){const cloud=list.find(s=>s.clientKey===item.id);if(!cloud||conflicts.value[item.id]||!sameForm(cloud.form,item.form)||cloud.count!==item.count)schemes.value=[item,...schemes.value.filter(s=>s.id!==item.id)]}
      const id = auth.user!.id
      if (!localStorage.getItem(SELECTION_MIGRATED_KEY(id))) {
        const legacy = parseLocal(localStorage.getItem(SELECTION_OWNED_KEY(id)))
        if (legacy.length) {
          preserveMigrationSource(SELECTION_OWNED_KEY(id))
          const ok = await importSchemes(current, legacy)
          if (!current.active()) return
          const local=schemes.value.filter(item=>item.pending||item.error||conflicts.value[item.id])
          if(ok.result!=='failed')schemes.value=ok.list.map(view)
          for(const item of [...local,...legacy.filter(item=>conflicts.value[item.id])])schemes.value=[item,...schemes.value.filter(s=>s.id!==item.id)]
          if (ok.result === 'imported') localStorage.setItem(SELECTION_MIGRATED_KEY(id), new Date().toISOString())
        } else localStorage.setItem(SELECTION_MIGRATED_KEY(id), 'empty')
      }
    } catch (e) {
      if (current.active()) error.value = comparisonError(e)
    } finally {
      if (current.active()) loading.value = false
    }
  }
  async function importSchemes(current: ReturnType<typeof session>, legacy: SavedSelectionScheme[]): Promise<{ result: 'imported' | 'conflict' | 'failed'; list: SelectionScheme[] }> {
    try {
      for (const scheme of legacy) {
        try {
          await createSelectionScheme(current.token, {
            clientKey: scheme.id, title: titleOf(scheme.form), form: scheme.form, count: scheme.count, createdAt: scheme.createdAt,
          })
        } catch (e) {
          if (!current.active()) throw e
          const payload = conflictPayload(e)
          if (!payload) throw e
          const cloud = payload.current as SelectionScheme | null
          if (payload.type === 'DELETED' || !cloud || !sameForm(cloud.form, scheme.form) || cloud.title !== titleOf(scheme.form)) {
            conflicts.value[scheme.id] = { type: payload.type, revision: payload.currentRevision, cloud, reviewing: false }
          }
        }
      }
      const list = await listSelectionSchemes(current.token)
      if (!current.active()) throw new Error('stale')
      const verified = legacy.every(scheme => list.some(item => item.clientKey === scheme.id && item.title === titleOf(scheme.form)
        && Date.parse(item.createdAt)===Date.parse(scheme.createdAt) && item.count === scheme.count && sameForm(item.form, scheme.form)))
      return { result: verified && !Object.keys(conflicts.value).length ? 'imported' : 'conflict', list }    } catch (e) {
      if (current.active()) error.value = comparisonError(e)
      return { result: 'failed', list: [] as SelectionScheme[] }
    }
  }
  async function importGuestSchemes(): Promise<'empty' | 'imported' | 'conflict' | 'failed'> {
    if (!signedIn.value) return 'failed'
    const legacy = parseLocal(localStorage.getItem(SELECTION_GUEST_KEY))
    if (!legacy.length) return 'empty'
    const current = session()
    try{preserveMigrationSource(SELECTION_GUEST_KEY)}catch{error.value='无法创建本机备份，未开始迁移。';return 'failed'}
    const result = await importSchemes(current, legacy)
    if (!current.active()) return 'failed'
    for(const item of legacy)if(conflicts.value[item.id])schemes.value=[item,...schemes.value.filter(s=>s.id!==item.id)]
    if (result.result === 'imported') {
      schemes.value = result.list.map(view)
      preserveMigrationSource(SELECTION_GUEST_KEY)
      notice.value = '本机择校方案已迁移到当前账号。'
      lastSyncedAt.value = new Date().toISOString()
    }
    return result.result
  }

  function save(plan: SelectionPlan) {
    const form = normalizeForm(plan.form)
    if (!signedIn.value) {
      const next = [{ id: plan.id, createdAt: plan.createdAt, form, count: plan.candidates.length, revision: null },
        ...schemes.value.filter(s => s.id !== plan.id)].slice(0, MAX_SCHEMES)
      try { localStorage.setItem(SELECTION_GUEST_KEY, JSON.stringify(next)); schemes.value = next; notice.value = ''; return true }
      catch { notice.value = '浏览器暂时无法收藏方案，请稍后重试。'; return false }
    }
    if (schemes.value.filter(item => !item.pending).length >= MAX_SCHEMES) { error.value = `命名择校方案最多 ${MAX_SCHEMES} 组。`; return false }
    const item: SavedSelectionScheme = { id: plan.id, createdAt: plan.createdAt, form, count: plan.candidates.length, revision: null, pending: true }
    schemes.value = [item, ...schemes.value.filter(s => s.id !== item.id)]
    const request=createAccountScheme(item);requests.set(item.id,request);void request.finally(()=>{if(requests.get(item.id)===request)requests.delete(item.id)})
    return true
  }
  async function saveConfirmed(plan:SelectionPlan):Promise<boolean>{
    if(!save(plan))return false
    if(!signedIn.value)return true
    const id=auth.user?.id,token=auth.token
    await requests.get(plan.id)
    if(id!==auth.user?.id||token!==auth.token)return false
    const item=schemes.value.find(s=>s.id===plan.id)
    return !!item && item.revision!==null && !item.error && !conflicts.value[plan.id]
  }
  async function createAccountScheme(item: SavedSelectionScheme) {
    const current = session()
    try {
      const data = await createSelectionScheme(current.token, {
        clientKey: item.id, title: titleOf(item.form), form: item.form, count: item.count, createdAt: item.createdAt,
      })
      if (!current.active()) return
      if (!schemes.value.some(value => value.id === item.id)) {
        void deleteSelectionScheme(current.token, data.clientKey, data.revision).catch(() => undefined)
        return
      }
      replace(item.id, view(data))
      error.value=''
      notice.value = '择校方案已保存到账号。'
      lastSyncedAt.value = new Date().toISOString()
    } catch (e) {
      if (!current.active()) return
      const target = schemes.value.find(value => value.id === item.id)
      const payload = conflictPayload(e)
      if (payload) {
        conflicts.value[item.id] = { type: payload.type, revision: payload.currentRevision, cloud: payload.current as SelectionScheme | null, reviewing: false }
        if (target) { target.pending = false; target.error = '' }
        notice.value = '择校方案与账号已有内容冲突，请在“我的择校方案”中处理。'
      } else if (target) {
        target.pending = false
        target.error = comparisonError(e)
        error.value = target.error
        notice.value = '择校方案保存失败，可稍后重试。'
      }
    }
  }
  function replace(id: string, next: SavedSelectionScheme) {
    schemes.value = schemes.value.map(item => item.id === id ? next : item)
  }
  function remove(id: string) {
    const target = schemes.value.find(item => item.id === id)
    if (!signedIn.value || !target || target.revision == null) {
      schemes.value = schemes.value.filter(item => item.id !== id)
      delete conflicts.value[id]
      if (!signedIn.value) {
        try { localStorage.setItem(SELECTION_GUEST_KEY, JSON.stringify(schemes.value)) } catch { notice.value = '未能删除本机方案，请稍后重试。' }
      }
      return
    }
    void (async () => {
      const current = session()
      try {
        await deleteSelectionScheme(current.token, id, target.revision!)
        if (!current.active()) return
        schemes.value = schemes.value.filter(item => item.id !== id)
        delete conflicts.value[id]
      } catch (e) {
        if (!current.active()) return
        const payload = conflictPayload(e)
        if (payload?.type === 'DELETED') {
          schemes.value = schemes.value.filter(item => item.id !== id)
          delete conflicts.value[id]
        } else if (payload) {
          conflicts.value[id] = { type: payload.type, revision: payload.currentRevision, cloud: payload.current as SelectionScheme | null, reviewing: false }
        } else {
          target.error = comparisonError(e)
          error.value = target.error
        }
      }
    })()
  }
  async function useLocal(id: string) {
    const state = conflicts.value[id]
    const target = schemes.value.find(item => item.id === id)
    if (!state || !target || state.type === 'DELETED' || state.revision == null) return
    const current = session()
    try {
      const data = await updateSelectionScheme(current.token, id, {
        title: titleOf(target.form), form: target.form, count: target.count, baseRevision: state.revision,
      })
      if (!current.active()) return
      replace(id, view(data)); delete conflicts.value[id]; error.value=''
      notice.value = '已使用本机择校条件覆盖账号内容。'
      lastSyncedAt.value = new Date().toISOString()
    } catch (e) {
      if (!current.active()) return
      const payload = conflictPayload(e)
      if (payload) conflicts.value[id] = { type: payload.type, revision: payload.currentRevision, cloud: payload.current as SelectionScheme | null, reviewing: false }
      else { target.error = comparisonError(e); error.value = target.error }
    }
  }
  function useCloud(id: string) {
    const cloud = conflicts.value[id]?.cloud
    if (!cloud) return
    replace(id, view(cloud)); delete conflicts.value[id]; error.value=''
  }
  function reselect(id: string) {
    const state = conflicts.value[id]
    if (state) state.reviewing = true
  }
  function viewDeleted(_id: string) { notice.value = '该择校方案已在账号中删除，本机副本仍保留，可另存为新方案。' }
  function saveAsNew(id: string) {
    const target = schemes.value.find(item => item.id === id)
    if (!target) return
    const next: SavedSelectionScheme = { ...target, id: crypto.randomUUID(), createdAt: new Date().toISOString(), revision: null, pending: true, error: '' }
    schemes.value = [next, ...schemes.value.filter(item => item.id !== id)]
    delete conflicts.value[id]
    void createAccountScheme(next)
  }
  function ignoreDeleted(id: string) {
    schemes.value = schemes.value.filter(item => item.id !== id)
    delete conflicts.value[id]
  }
  function retry(id?: string) {
    if (id) {
      const target = schemes.value.find(item => item.id === id)
      if (target?.error && !target.pending) { target.error = ''; target.pending = true; void createAccountScheme(target) }
      return
    }
    error.value = ''
    schemes.value.filter(item => item.error && !item.pending).forEach(item => { item.error = ''; item.pending = true; void createAccountScheme(item) })
  }

  watch([() => auth.user?.id,()=>auth.token], () => {
    generation++
    reset()
    if (signedIn.value) {restoreDraft();void loadAccount(session())}
    else loadGuest()
  }, { immediate: true, flush: 'sync' })

  return {
    schemes, notice, error, conflicts, loading, signedIn, status, statusText, lastSyncedAt,
    save, saveConfirmed, remove, useLocal, useCloud, reselect, viewDeleted, saveAsNew, ignoreDeleted, retry, importGuestSchemes,
  }
})
