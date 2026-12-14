import { defineStore } from 'pinia'
import { computed, ref, watch } from 'vue'
import { preserveMigrationSource } from './workspaceKeys'
import { precheckWorkspaceImport, confirmWorkspaceImport, type ImportReport, type WorkspaceImportRequest } from '@/api/modules/workspace'
import { auth } from '@/stores/auth'
import { identityKey, readRefs, type ComparisonRef } from '@/features/comparison/data'
import {
  comparisonError, conflictPayload, createScheme, deleteScheme as deleteSchemeRequest, getCurrent, listSchemes, putCurrent, updateScheme,
  type ConflictPayload, type ConflictType, type CurrentState, type Scheme, type Validation,
} from '@/api/modules/comparison'

export interface ComparisonScheme {
  id: string
  title: string
  createdAt: string
  entries: ComparisonRef[]
  revision: number | null
  stale?: boolean
  pending?: boolean
  error?: string
  validation?: Validation[]
}
export type SyncStatus = 'local' | 'pending' | 'saved' | 'error' | 'conflict' | 'stale'
export interface ConflictState {
  type: ConflictType
  revision: number | null
  cloud: CurrentState | Scheme | null
  differences: Validation[]
  reviewing: boolean
}
interface DraftState {
  selected: ComparisonRef[]
  baseRevision: number
  status: SyncStatus
  validations: Validation[]
  conflict: ConflictState | null
  lastSyncedAt: string | null
}
interface LegacyData { selected: ComparisonRef[]; schemes: ComparisonScheme[] }

const MAX_ENTRIES = 4
const MAX_SCHEMES = 12
const AUTOSAVE_DELAY = 600
const GUEST_KEY = 'xiaoyi-comparison-v1-guest'
const accountKey = (id: number) => `xiaoyi-comparison-v1-${id}`
const draftKey = (id: number) => `xiaoyi-comparison-draft-v1-${id}`
const migratedKey = (id: number) => `xiaoyi-comparison-migrated-v1-${id}`

function copyRef(ref: ComparisonRef): ComparisonRef {
  return { school: ref.school, college: ref.college, campus: ref.campus, majorId: ref.majorId, dataYear: ref.dataYear, planYear: ref.planYear }
}
function sameRefs(a: ComparisonRef[] | null | undefined, b: ComparisonRef[] | null | undefined): boolean {
  if (!a || !b || a.length !== b.length) return false
  return a.every((ref, index) => {
    const other = b[index]!
    return ref.school === other.school && ref.college === other.college
      && (ref.campus || '') === (other.campus || '') && ref.majorId === other.majorId
      && ref.dataYear === other.dataYear && ref.planYear === other.planYear
  })
}
function hasStale(validation: Validation[] | null | undefined): boolean {
  return !!validation?.some(value => value.status !== 'OK')
}
function schemeFromServer(scheme: Scheme): ComparisonScheme {
  return {
    id: scheme.clientKey, title: scheme.title, createdAt: scheme.createdAt, entries: readRefs(scheme.entries),
    revision: scheme.revision, stale: scheme.stale, validation: scheme.validation,
  }
}

export const useComparisonStore = defineStore('comparison', () => {
  const importReview = ref<ImportReport | null>(null)
  const importSource = ref<string | null>(null)
  const selected = ref<ComparisonRef[]>([])
  const schemes = ref<ComparisonScheme[]>([])
  const revision = ref(0)
  const status = ref<SyncStatus>('local')
  const validations = ref<Validation[]>([])
  const conflict = ref<ConflictState | null>(null)
  const schemeConflicts = ref<Record<string, ConflictState>>({})
  const storageNotice = ref('')
  const notice = ref('')
  const error = ref('')
  const migrationNotice = ref('')
  const migrationStatus = ref<'idle' | 'running' | 'done' | 'conflict' | 'failed'>('idle')
  const lastSyncedAt = ref<string | null>(null)
  const loading = ref(false)
  const saving = ref(false)
  const loaded = ref(false)

  let resetting = false
  let generation = 0
  let editSeq = 0
  let pendingAgain = false
  let saveTimer: ReturnType<typeof setTimeout> | undefined
  let noticeTimer: ReturnType<typeof setTimeout> | undefined
  let inFlight: Promise<void> | null = null
  const tasks = new Set<Promise<unknown>>()

  function setNotice(message: string) {
    notice.value = message
    clearTimeout(noticeTimer)
    if (message) noticeTimer = setTimeout(() => { notice.value = '' }, 6000)
  }

  // 账号模式下读写都走账号接口；令牌缺失时请求会得到 401（登录过期），不会退回游客本机数据。
  const signedIn = computed(() => !!auth.user)
  const busy = computed(() => loading.value || saving.value)
  const dirty = computed(() => status.value === 'pending' || status.value === 'error' || status.value === 'conflict')
  const statusText = computed(() => {
    if (!signedIn.value) return '仅存本机'
    switch (status.value) {
      case 'pending': return '等待同步'
      case 'saved': return '已保存到账号'
      case 'error': return '同步失败，可重试'
      case 'conflict': return '存在冲突，尚未同步'
      case 'stale': return '资料已变化，待确认'
      default: return '仅存本机'
    }
  })

  function session() {
    const id = auth.user?.id, token = auth.token, current = generation
    return { token: token || '', active: () => id === auth.user?.id && token === auth.token && current === generation }
  }
  function track<T>(task: Promise<T>) { tasks.add(task); void task.finally(() => tasks.delete(task)); return task }

  function persistGuest() {
    try {
      localStorage.setItem(GUEST_KEY, JSON.stringify({ selected: selected.value, schemes: schemes.value }))
      storageNotice.value = ''
      return true
    } catch {
      storageNotice.value = '浏览器暂时无法保存更改，当前内容仅在本次页面中保留。'
      return false
    }
  }
  function persistSchemes() {
    if(!auth.user||resetting)return
    try {localStorage.setItem(`xiaoyi-comparison-scheme-draft-v1-${auth.user.id}`,JSON.stringify({schemes:schemes.value.filter(v=>v.pending||v.error||schemeConflicts.value[v.id]),conflicts:schemeConflicts.value}))}
    catch{storageNotice.value='方案草稿保存失败，请勿关闭页面。'}
  }
  watch([schemes,schemeConflicts],persistSchemes,{deep:true,flush:'sync'})
  function persistDraft() {
    if (!signedIn.value || !auth.user) return
    try {
      const draft: DraftState = {
        selected: selected.value.map(copyRef), baseRevision: revision.value, status: status.value,
        validations: validations.value, conflict: conflict.value, lastSyncedAt: lastSyncedAt.value,
      }
      localStorage.setItem(draftKey(auth.user.id), JSON.stringify(draft))
    } catch { storageNotice.value='本机草稿保存失败，请勿关闭页面。' }
  }
  function readDraft(id: number): DraftState | null {
    try {
      const value = JSON.parse(localStorage.getItem(draftKey(id)) || 'null')
      if (!value || typeof value !== 'object' || !Array.isArray(value.selected)) return null
      const status: SyncStatus = ['pending', 'saved', 'error', 'conflict', 'stale'].includes(value.status) ? value.status : 'pending'
      return {
        selected: readRefs(value.selected), baseRevision: Number.isInteger(value.baseRevision) ? value.baseRevision : 0,
        status, validations: Array.isArray(value.validations) ? value.validations : [],
        conflict: value.conflict && typeof value.conflict.type === 'string' ? value.conflict : null,
        lastSyncedAt: typeof value.lastSyncedAt === 'string' ? value.lastSyncedAt : null,
      }
    } catch { return null }
  }
  function readLegacy(key: string): LegacyData | null {
    try {
      const data = JSON.parse(localStorage.getItem(key) || 'null')
      if (!data || typeof data !== 'object') return null
      const schemesValue = Array.isArray(data.schemes) ? data.schemes : []
      return {
        selected: readRefs(data.selected),
        schemes: schemesValue.filter((s: unknown): s is ComparisonScheme =>
          !!s && typeof s === 'object' && 'id' in s && typeof s.id === 'string'
          && 'title' in s && typeof s.title === 'string'
          && 'createdAt' in s && typeof s.createdAt === 'string' && Number.isFinite(Date.parse(s.createdAt))
          && 'entries' in s && Array.isArray(s.entries))
          .map((s: ComparisonScheme) => ({ id: s.id, title: s.title.slice(0, 60), createdAt: s.createdAt, entries: readRefs(s.entries), revision: null }))
          .filter((s: ComparisonScheme) => s.entries.length).slice(0, MAX_SCHEMES),
      }
    } catch { return null }
  }
  function loadGuest() {
    selected.value = []; schemes.value = []; validations.value = []; conflict.value = null
    schemeConflicts.value = {}; revision.value = 0; status.value = 'local'; loaded.value = true
    storageNotice.value = ''; error.value = ''; notice.value = ''; lastSyncedAt.value = null
    try {
      const data = JSON.parse(localStorage.getItem(GUEST_KEY) || '{}')
      selected.value = readRefs(data?.selected)
      if (Array.isArray(data?.schemes)) {
        schemes.value = data.schemes.filter((s: unknown): s is ComparisonScheme =>
          !!s && typeof s === 'object' && 'id' in s && typeof s.id === 'string'
          && 'title' in s && typeof s.title === 'string'
          && 'createdAt' in s && typeof s.createdAt === 'string' && Number.isFinite(Date.parse(s.createdAt))
          && 'entries' in s && Array.isArray(s.entries))
          .map((s: ComparisonScheme) => ({ id: s.id, title: s.title.slice(0, 60), createdAt: s.createdAt, entries: readRefs(s.entries), revision: null }))
          .filter((s: ComparisonScheme) => s.entries.length).slice(0, MAX_SCHEMES)
      }
    } catch { storageNotice.value = '本机对比记录无法读取，请重新选择；原记录未删除。' }
  }

  function resetAccount() {
    resetting=true
    importReview.value=null;importSource.value=null
    selected.value = []; schemes.value = []; validations.value = []; conflict.value = null
    schemeConflicts.value = {}; revision.value = 0; status.value = 'local'; loaded.value = false
    storageNotice.value = ''; error.value = ''; notice.value = ''; migrationNotice.value = ''
    migrationStatus.value = 'idle'; lastSyncedAt.value = null
    resetting=false
  }

  async function loadAccount(current: ReturnType<typeof session>) {
    loading.value = true; error.value = ''
    try {
      const [state, list] = await Promise.all([getCurrent(current.token), listSchemes(current.token)])
      if (!current.active()) return
      const id = auth.user!.id
      const draft = readDraft(id)
      const useDraft = !!draft && draft.status !== 'saved'
      if (useDraft) {
        selected.value = draft!.selected
        revision.value = draft!.baseRevision
        validations.value = draft!.validations
        conflict.value = draft!.conflict
        lastSyncedAt.value = draft!.lastSyncedAt
        status.value = draft!.status === 'conflict' ? 'conflict' : draft!.status === 'stale' ? 'stale' : 'pending'
      } else {
        selected.value = readRefs(state.selected)
        revision.value = state.revision
        validations.value = state.validation || []
        conflict.value = null
        lastSyncedAt.value = null
        status.value = hasStale(validations.value) ? 'stale' : 'saved'
      }
      const savedDraft = localStorage.getItem(`xiaoyi-comparison-scheme-draft-v1-${id}`)
      let schemeDraft: { conflicts?: Record<string, ConflictState>; schemes?: ComparisonScheme[] } | null = null
      if (savedDraft) {
        try {
          const parsed = JSON.parse(savedDraft) as { conflicts?: Record<string, ConflictState>; schemes?: ComparisonScheme[] } | null
          if (parsed && typeof parsed === 'object') schemeDraft = parsed
        } catch {
          schemeDraft = null
        }
      }
      schemes.value=list.map(schemeFromServer)
      if(schemeDraft){schemeConflicts.value=schemeDraft.conflicts||{};for(const item of schemeDraft.schemes||[]){schemes.value=[item.pending?{...item,pending:false,error:'上次保存未确认，请重试。'}:item,...schemes.value.filter(s=>s.id!==item.id)]}}
      loaded.value = true
      if (!useDraft) await migrate(current, state)
      if (current.active() && status.value === 'pending') schedule()
    } catch (e) {
      if (current.active()) { status.value = 'error'; error.value = comparisonError(e) }
    } finally {
      if (current.active()) loading.value = false
    }
  }

  async function migrate(current: ReturnType<typeof session>, state: CurrentState) {
    const id = auth.user?.id
    if (!id) return
    try {
      if (localStorage.getItem(migratedKey(id))) return
      const legacy = readLegacy(accountKey(id))
      if (!legacy || (!legacy.selected.length && !legacy.schemes.length)) {
        localStorage.setItem(migratedKey(id), 'empty')
        return
      }
      preserveMigrationSource(accountKey(id))
      const review=await precheckWorkspaceImport(current.token,importBody(legacy,false))
      if(!current.active())return
      if(review.results.some(r=>r.status==='DATA_CHANGED')){importReview.value=review;importSource.value=accountKey(id);migrationStatus.value='conflict';migrationNotice.value='旧方案资料已变化，请查看差异后选择原样导入。';return}
      migrationStatus.value = 'running'

      let currentOk = true
      if (legacy.selected.length) {
        if (state.selected.length === 0) {
          try {
            const saved = await putCurrent(current.token, legacy.selected.map(copyRef), state.revision)
            if (!current.active()) return
            revision.value = saved.revision
            validations.value = saved.validation || []
          } catch (e) {
            if (!current.active()) return
            if (conflictPayload(e)) currentOk = false
            else { migrationStatus.value = 'failed'; return }
          }
        } else {
          currentOk = sameRefs(state.selected, legacy.selected)
        }
      }

      for (const scheme of legacy.schemes) {
        try {
          await createScheme(current.token, { clientKey: scheme.id, title: scheme.title, entries: scheme.entries.map(copyRef), createdAt: scheme.createdAt })
        } catch (e) {
          if (!current.active()) return
          const payload = conflictPayload(e)
          if (payload?.type === 'DELETED') {
            schemeConflicts.value[scheme.id] = { type: 'DELETED', revision: payload.currentRevision, cloud: null, differences: [], reviewing: false }
          } else if (payload) {
            const cloud = payload.current as Scheme | null
            const identical = !!cloud && sameRefs(cloud.entries, scheme.entries) && cloud.title === scheme.title
            if (!identical) schemeConflicts.value[scheme.id] = { type: payload.type, revision: payload.currentRevision, cloud, differences: payload.differences || [], reviewing: false }
          } else {
            migrationStatus.value = 'failed'
            return
          }
        }
      }

      const [back, list] = await Promise.all([getCurrent(current.token), listSchemes(current.token)])
      if (!current.active()) return
      const currentVerified = !legacy.selected.length || sameRefs(back.selected, legacy.selected)
      const schemesVerified = legacy.schemes.every(scheme => list.some(item =>
        item.clientKey === scheme.id && item.title === scheme.title && sameRefs(item.entries, scheme.entries) && Date.parse(item.createdAt)===Date.parse(scheme.createdAt)))
      if (currentOk && currentVerified && schemesVerified && !Object.keys(schemeConflicts.value).length) {
        localStorage.setItem(migratedKey(id), new Date().toISOString())
        migrationStatus.value = 'done'
        migrationNotice.value = '已把本机对比数据迁移到当前账号。'
        selected.value = readRefs(back.selected)
        revision.value = back.revision
        validations.value = back.validation || []
        status.value = hasStale(validations.value) ? 'stale' : 'saved'
        schemes.value = list.map(schemeFromServer)
        return
      }
      // 回读不一致：保留本机原稿，进入冲突，原键不删除。
      migrationStatus.value = 'conflict'
      migrationNotice.value = '本机对比数据与账号现状不一致，已保留本机原稿，请选择保留方式。'
      selected.value = legacy.selected
      revision.value = back.revision
      validations.value = back.validation || []
      schemes.value = list.map(schemeFromServer)
      for (const scheme of legacy.schemes) {
        if(schemeConflicts.value[scheme.id] || !schemes.value.some(item=>item.id===scheme.id))schemes.value=[{...scheme,pending:false},...schemes.value.filter(item=>item.id!==scheme.id)]
      }
      conflict.value = { type: 'REVISION_CONFLICT', revision: back.revision, cloud: back, differences: [], reviewing: false }
      status.value = 'conflict'
    } catch {
      if (current.active()) migrationStatus.value = 'failed'
    }
  }

  function importBody(legacy:LegacyData,preserve:boolean):WorkspaceImportRequest {
    return {mode:preserve?'PRESERVE_HISTORY':'CURRENT_ONLY',...(legacy.selected.length?{comparisonCurrent:{selected:legacy.selected.map(copyRef)}}:{}),comparisonSchemes:legacy.schemes.map(s=>({clientKey:s.id,title:s.title,entries:s.entries.map(copyRef),createdAt:s.createdAt}))}
  }
  function showImportReview(report:ImportReport,key:string,legacy:LegacyData){
    importReview.value=report;importSource.value=key
    migrationNotice.value='部分数据需要核对，原稿与备份保留在本机。'
    for(const item of report.results){
      if(!['CONFLICT','DELETED'].includes(item.status))continue
      if(item.category==='COMPARISON_CURRENT'){selected.value=legacy.selected;conflict.value={type:'REVISION_CONFLICT',revision:item.revision,cloud:item.current as CurrentState,differences:[],reviewing:false};status.value='conflict';persistDraft()}
      else if(item.category==='COMPARISON_SCHEME'&&item.clientKey){const local=legacy.schemes.find(s=>s.id===item.clientKey);if(local){schemes.value=[local,...schemes.value.filter(s=>s.id!==local.id)];schemeConflicts.value[local.id]={type:item.status==='DELETED'?'DELETED':'REVISION_CONFLICT',revision:item.revision,cloud:item.current as Scheme|null,differences:[],reviewing:false}}}
    }
  }
  async function importSourceData(key:string,preserve:boolean):Promise<'empty'|'imported'|'conflict'|'failed'> {
    if(!auth.user)return 'failed'
    const current=session(),id=auth.user.id,legacy=readLegacy(key)
    if(!legacy || (!legacy.selected.length&&!legacy.schemes.length))return 'empty'
    try{
      preserveMigrationSource(key)
      const body=importBody(legacy,preserve)
      const review=await precheckWorkspaceImport(current.token,body)
      if(!current.active())return 'failed'
      if(review.results.some(r=>!['READY','IDENTICAL'].includes(r.status))){showImportReview(review,key,legacy);return 'conflict'}
      const report=await confirmWorkspaceImport(current.token,body)
      if(!current.active())return 'failed'
      if(report.results.some(r=>!['IMPORTED','IDENTICAL'].includes(r.status))){showImportReview(report,key,legacy);return 'conflict'}
      const [back,list]=await Promise.all([getCurrent(current.token),listSchemes(current.token)])
      if(!current.active())return 'failed'
      if((legacy.selected.length&&!sameRefs(back.selected,legacy.selected))||!legacy.schemes.every(s=>list.some(r=>r.clientKey===s.id&&r.title===s.title&&sameRefs(r.entries,s.entries)&&Date.parse(r.createdAt)===Date.parse(s.createdAt))))return 'conflict'
      selected.value=readRefs(back.selected);revision.value=back.revision;validations.value=back.validation||[];schemes.value=list.map(schemeFromServer)
      status.value=hasStale(validations.value)?'stale':'saved';lastSyncedAt.value=new Date().toISOString();importReview.value=null;importSource.value=null
      if(key===accountKey(id))localStorage.setItem(migratedKey(id),new Date().toISOString())
      migrationStatus.value='done';migrationNotice.value='已逐项核对并导入；本机原稿及备份保留。';persistDraft();return 'imported'
    }catch{if(current.active())migrationNotice.value='导入未完成，原稿保留，可重试。';return 'failed'}
  }
  function importGuestComparison(){return importSourceData(GUEST_KEY,false)}
  async function confirmHistoricalImport(){
    const key=importSource.value
    if(!key)return
    const result=await importSourceData(key,true)
    if(result==='imported'&&key===GUEST_KEY&&auth.user){const claims=JSON.parse(localStorage.getItem('xiaoyi-guest-migration-claimed-v1')||'{}');claims.comparison=auth.user.id;localStorage.setItem('xiaoyi-guest-migration-claimed-v1',JSON.stringify(claims))}
  }

  function schedule() {
    clearTimeout(saveTimer)
    if (!signedIn.value || status.value === 'conflict' || status.value === 'stale') return
    saveTimer = setTimeout(() => { void flush() }, AUTOSAVE_DELAY)
  }
  function markDirty() {
    editSeq++
    if (!signedIn.value) { status.value = 'local'; return persistGuest() }
    validations.value = []
    if (status.value !== 'conflict' && status.value !== 'stale') status.value = 'pending'
    error.value = ''
    persistDraft()
    schedule()
  }
  async function doSave() {
    if (!signedIn.value || status.value === 'conflict' || status.value === 'stale') return
    const current = session()
    const seq = editSeq
    const snapshot = selected.value.map(copyRef)
    const base = revision.value
    saving.value = true
    status.value = 'pending'
    try {
      const data = await putCurrent(current.token, snapshot, base)
      if (!current.active()) return
      revision.value = data.revision
      validations.value = data.validation || []
      if (seq === editSeq) {
        conflict.value = null
        status.value = hasStale(validations.value) ? 'stale' : 'saved'
        lastSyncedAt.value = new Date().toISOString()
        persistDraft()
      } else {
        pendingAgain = true
      }
    } catch (e) {
      if (!current.active()) return
      const payload = conflictPayload(e)
      if (payload?.type === 'DATA_CHANGED') {
        validations.value = payload.differences || []
        conflict.value = { type: 'DATA_CHANGED', revision: payload.currentRevision ?? revision.value, cloud: payload.current, differences: payload.differences || [], reviewing: false }
        status.value = 'stale'
        persistDraft()
      } else if (payload) {
        enterConflict(payload)
      } else {
        status.value = 'error'
        error.value = comparisonError(e)
        persistDraft()
      }
    } finally {
      if (current.active()) saving.value = false
    }
  }
  function saveNow(): Promise<void> {
    if (!signedIn.value) return Promise.resolve()
    if (inFlight) { pendingAgain = true; return inFlight }
    const task = doSave().finally(() => { if (inFlight === task) inFlight = null })
    inFlight = task
    return task
  }
  async function flush() {
    clearTimeout(saveTimer)
    saveTimer = undefined
    let guard = 0
    while (signedIn.value && status.value === 'pending' && guard++ < 5) {
      pendingAgain = false
      await saveNow()
      if (!pendingAgain) break
    }
    await Promise.all([...tasks])
  }
  function enterConflict(payload: ConflictPayload) {
    conflict.value = { type: payload.type, revision: payload.currentRevision, cloud: payload.current, differences: payload.differences || [], reviewing: false }
    status.value = 'conflict'
    persistDraft()
  }

  function add(item: ComparisonRef): string {
    if (selected.value.some(value => identityKey(value) === identityKey(item))) return '该招生条目已在对比中。'
    if (selected.value.length >= MAX_ENTRIES) return `最多同时对比 ${MAX_ENTRIES} 个招生条目，请先移除一个。`
    selected.value = [...selected.value, copyRef(item)]
    markDirty()
    return ''
  }
  function remove(item: ComparisonRef) {
    selected.value = selected.value.filter(value => identityKey(value) !== identityKey(item))
    markDirty()
  }
  function move(index: number, delta: number) {
    const target = index + delta
    if (index < 0 || index >= selected.value.length || target < 0 || target >= selected.value.length) return
    const next = [...selected.value]
    ;[next[index], next[target]] = [next[target]!, next[index]!]
    selected.value = next
    markDirty()
  }

  function save(title: string): boolean {
    if (!selected.value.length || !title.trim()) return false
    const trimmed = title.trim().slice(0, 60)
    if (!signedIn.value) {
      schemes.value = [{ id: crypto.randomUUID(), title: trimmed, createdAt: new Date().toISOString(), entries: selected.value.map(copyRef), revision: null }, ...schemes.value].slice(0, MAX_SCHEMES)
      return persistGuest()
    }
    if (schemes.value.filter(item => !item.pending).length >= MAX_SCHEMES) { error.value = `命名对比方案最多 ${MAX_SCHEMES} 组。`; return false }
    const item: ComparisonScheme = {
      id: crypto.randomUUID(), title: trimmed, createdAt: new Date().toISOString(),
      entries: selected.value.map(copyRef), revision: null, pending: true,
    }
    schemes.value = [item, ...schemes.value]
    void track(createAccountScheme(item))
    return true
  }
  async function createAccountScheme(item: ComparisonScheme) {
    const current = session()
    try {
      const data = await createScheme(current.token, { clientKey: item.id, title: item.title, entries: item.entries.map(copyRef), createdAt: item.createdAt })
      if (!current.active()) return
      if (!schemes.value.some(value => value.id === item.id)) {
        // 创建期间本机已删除：撤销刚写入的云端记录，避免留下孤儿方案。
        void deleteSchemeRequest(current.token, data.clientKey, data.revision).catch(() => undefined)
        return
      }
      replaceScheme(item.id, schemeFromServer(data))
      setNotice('对比方案已保存到账号。')
    } catch (e) {
      if (!current.active()) return
      const payload = conflictPayload(e)
      const target = schemes.value.find(value => value.id === item.id)
      if (payload) {
        schemeConflicts.value[item.id] = { type: payload.type, revision: payload.currentRevision, cloud: payload.current, differences: payload.differences || [], reviewing: false }
        if (target) { target.pending = false; target.error = '' }
        setNotice('方案与账号内容冲突，请在“我的方案”中处理。')
      } else if (target) {
        target.pending = false
        target.error = comparisonError(e)
        error.value = target.error
        setNotice('方案保存失败，可在“我的方案”中查看并重试。')
      }
    }
  }
  function retryScheme(id:string){const item=schemes.value.find(s=>s.id===id);if(!item||item.pending||schemeConflicts.value[id])return;item.error='';item.pending=true;void track(createAccountScheme(item))}
  function replaceScheme(id: string, next: ComparisonScheme) {
    schemes.value = schemes.value.map(item => item.id === id ? next : item)
  }

  function restore(scheme: ComparisonScheme) {
    selected.value = readRefs(scheme.entries)
    if (!signedIn.value) { status.value = 'local'; persistGuest(); return }
    validations.value = scheme.validation || []
    if (hasStale(validations.value)) { status.value = 'stale'; persistDraft(); return }
    markDirty()
  }

  function deleteScheme(id: string) {
    const target = schemes.value.find(item => item.id === id)
    if (!signedIn.value || !target || target.revision == null) {
      schemes.value = schemes.value.filter(item => item.id !== id)
      delete schemeConflicts.value[id]
      if (!signedIn.value) persistGuest()
      return
    }
    void track((async () => {
      const current = session()
      try {
        await deleteSchemeRequest(current.token, id, target.revision!)
        if (!current.active()) return
        schemes.value = schemes.value.filter(item => item.id !== id)
        delete schemeConflicts.value[id]
      } catch (e) {
        if (!current.active()) return
        const payload = conflictPayload(e)
        if (payload?.type === 'DELETED') {
          schemes.value = schemes.value.filter(item => item.id !== id)
          delete schemeConflicts.value[id]
        } else if (payload) {
          schemeConflicts.value[id] = { type: payload.type, revision: payload.currentRevision, cloud: payload.current, differences: payload.differences || [], reviewing: false }
        } else {
          target.error = comparisonError(e)
          error.value = target.error
        }
      }
    })())
  }

  async function useLocal() {
    const state = conflict.value
    if (!state || state.type === 'DELETED') return
    revision.value = state.revision ?? revision.value
    conflict.value = null
    status.value = 'pending'
    persistDraft()
    await flush()
  }
  function useCloud() {
    const state = conflict.value
    const cloud = state?.cloud as CurrentState | null
    if (!cloud || !('selected' in cloud)) return
    selected.value = readRefs(cloud.selected)
    revision.value = cloud.revision
    validations.value = cloud.validation || []
    conflict.value = null
    status.value = hasStale(validations.value) ? 'stale' : 'saved'
    persistDraft()
  }
  function reselect() {
    if (conflict.value) { conflict.value.reviewing = true; status.value = 'conflict' }
  }
  async function confirmStale() {
    const values = validations.value
    if (!values.some(value => value.status !== 'OK')) { status.value = 'pending'; await flush(); return }
    const next = selected.value.map(copyRef)
    for (const value of values) {
      if (value.status === 'OK') continue
      if (!value.current || value.position >= next.length) {
        error.value = '部分条目已失效，请移除后重新选择。'
        return
      }
      next[value.position] = copyRef(value.current)
    }
    selected.value = next
    validations.value = []
    if (conflict.value?.type === 'DATA_CHANGED' && conflict.value.revision != null) revision.value = conflict.value.revision
    conflict.value = null
    status.value = 'pending'
    persistDraft()
    await flush()
  }
  function retry() { if (status.value === 'error') { status.value = 'pending'; persistDraft() } void flush() }

  async function useLocalScheme(id: string) {
    const state = schemeConflicts.value[id]
    const target = schemes.value.find(item => item.id === id)
    if (!state || !target || state.type === 'DELETED' || state.revision == null) return
    const current = session()
    try {
      const data = await updateScheme(current.token, id, { title: target.title, entries: target.entries.map(copyRef), baseRevision: state.revision })
      if (!current.active()) return
      replaceScheme(id, schemeFromServer(data)); delete schemeConflicts.value[id]
      setNotice('已使用本机方案覆盖账号内容。')
    } catch (e) {
      if (!current.active()) return
      const payload = conflictPayload(e)
      if (payload) schemeConflicts.value[id] = { type: payload.type, revision: payload.currentRevision, cloud: payload.current, differences: payload.differences || [], reviewing: false }
      else { target.error = comparisonError(e); error.value = target.error }
    }
  }
  function useCloudScheme(id: string) {
    const cloud = schemeConflicts.value[id]?.cloud as Scheme | null
    if (!cloud) return
    replaceScheme(id, schemeFromServer(cloud))
    delete schemeConflicts.value[id]
  }
  function reselectScheme(id: string) {
    const state = schemeConflicts.value[id]
    if (state) state.reviewing = true
  }
  function viewDeletedScheme(_id: string) { setNotice('该方案已在账号中删除，本机草稿仍保留，可另存为新方案。') }
  function saveAsNewScheme(id: string) {
    const target = schemes.value.find(item => item.id === id)
    if (!target) return
    const next: ComparisonScheme = { ...target, id: crypto.randomUUID(), createdAt: new Date().toISOString(), revision: null, pending: true, error: '' }
    schemes.value = [next, ...schemes.value.filter(item => item.id !== id)]
    delete schemeConflicts.value[id]
    void track(createAccountScheme(next))
  }
  function ignoreDeletedScheme(id: string) {
    schemes.value = schemes.value.filter(item => item.id !== id)
    delete schemeConflicts.value[id]
  }

  function validationAt(index: number): Validation | null {
    return validations.value.find(value => value.position === index && value.status !== 'OK') || null
  }
  function staleReason(index: number): string {
    const value = validationAt(index)
    if (!value) return ''
    if (value.status === 'MISSING') return '专业记录已失效'
    const labels: Record<string, string> = {
      YEAR_MISMATCH: '年份与当前资料不一致', YEAR_NULL_NOT_ALLOWED: '当前资料已标注年份',
      YEAR_NOT_RECORDED: '当前资料没有该年份', CAMPUS_MISMATCH: '校区已变化',
      SCHOOL_MISMATCH: '学校已变化', COLLEGE_MISMATCH: '学院已变化',
      RECORD_NOT_FOUND: '专业记录已失效',
    }
    return value.differences.map(difference => labels[difference.reason] || difference.reason).join('；') || '资料已变化'
  }

  watch(() => [auth.user?.id, auth.token] as const, () => {
    generation++
    clearTimeout(saveTimer); saveTimer = undefined
    clearTimeout(noticeTimer)
    inFlight = null; pendingAgain = false; editSeq = 0
    if (signedIn.value) {
      resetAccount()
      const current = session()
      const id=auth.user!.id,draft=readDraft(id)
      if(draft){selected.value=draft.selected;revision.value=draft.baseRevision;validations.value=draft.validations;conflict.value=draft.conflict;status.value=draft.status;lastSyncedAt.value=draft.lastSyncedAt}
      const raw=localStorage.getItem(`xiaoyi-comparison-scheme-draft-v1-${id}`)
      if(raw){try{const d=JSON.parse(raw);resetting=true;schemes.value=(d.schemes||[]).map((item:ComparisonScheme)=>item.pending?{...item,pending:false,error:'上次保存未确认，请重试。'}:item);schemeConflicts.value=d.conflicts||{}}catch{storageNotice.value='方案草稿无法读取，请保留本机数据。'}finally{resetting=false}}
      void loadAccount(current)
    } else {
      loadGuest()
    }
  }, { immediate: true, flush: 'sync' })

  return {
    importReview,importSource,confirmHistoricalImport,selected, schemes, revision, status, statusText, validations, conflict, schemeConflicts,
    storageNotice, notice, error, migrationNotice, migrationStatus, lastSyncedAt, loading, saving, loaded,
    signedIn, busy, dirty, add, remove, move, save, restore, deleteScheme,
    useLocal, useCloud, reselect, confirmStale, retry, retryScheme, flush, importGuestComparison,
    useLocalScheme, useCloudScheme, reselectScheme, viewDeletedScheme, saveAsNewScheme, ignoreDeletedScheme,
    validationAt, staleReason,
  }
})
