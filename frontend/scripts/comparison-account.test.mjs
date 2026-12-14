import { after, beforeEach, test } from 'node:test'
import assert from 'node:assert/strict'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'
import { createPinia, setActivePinia } from 'pinia'

class MemoryStorage {
  values = new Map(); fail = false
  getItem(key) { return this.values.get(key) ?? null }
  setItem(key, value) { if (this.fail) throw new Error('storage unavailable'); this.values.set(key, String(value)) }
  removeItem(key) { this.values.delete(key) }
  clear() { this.values.clear(); this.fail = false }
}
globalThis.localStorage = new MemoryStorage()
globalThis.sessionStorage = new MemoryStorage()
const root = fileURLToPath(new URL('../', import.meta.url))
const server = await createServer({ configFile: false, root, appType: 'custom', resolve: { alias: { '@': fileURLToPath(new URL('../src', import.meta.url)) } }, server: { middlewareMode: true, hmr: false }, optimizeDeps: { noDiscovery: true } })
const { http, toApiError } = await server.ssrLoadModule('/src/api/http.ts')
const { auth } = await server.ssrLoadModule('/src/stores/auth.ts')
const { useComparisonStore } = await server.ssrLoadModule('/src/stores/comparison.ts')
const { identityKey } = await server.ssrLoadModule('/src/features/comparison/data.ts')
after(() => server.close())

const ref = (id, dataYear = 2026, planYear = 2027) => ({ school: '测试学校', college: '测试学院', campus: '测试校区', majorId: id, dataYear, planYear })
const state = (selected = [], revision = 0, validation = []) => ({ selected, revision, updatedAt: null, validation })
const account = (id) => { auth.token = `token-${id}`; auth.user = { id, username: `user-${id}`, roles: ['USER'] } }
const tick = () => new Promise(resolve => setTimeout(resolve, 0))
const settle = async (times = 20) => { for (let i = 0; i < times; i++) await tick() }
const deferred = () => { let resolve; const promise = new Promise(done => { resolve = done }); return { promise, resolve } }
const serverScheme = (body, revision = 0) => ({ clientKey: body.clientKey, title: body.title, entries: body.entries, revision, createdAt: body.createdAt, updatedAt: body.createdAt, stale: false, validation: [] })

let respond = () => { throw new Error('Unexpected request') }
let calls = 0
let store
beforeEach(() => {
  if (store) { store.$dispose(); store = null }
  auth.user = null; auth.token = ''; localStorage.clear(); sessionStorage.clear()
  setActivePinia(createPinia())
  calls = 0
  respond = () => { calls++; throw new Error('Unexpected request') }
  http.request = async config => ({ data: { success: true, data: config.url==='/workspace/import/precheck'?{results:[],summary:{}}:await respond(config) } })
})
function newStore() { store = useComparisonStore(); return store }

test('409 payloads keep type/revision/cloud content and differences', () => {
  const error = toApiError({ code: 'ERR_BAD_RESPONSE', response: { status: 409, data: { success: false, message: '资料已变化', data: { type: 'DATA_CHANGED', currentRevision: 2, differences: [{ position: 0 }] } } } })
  assert.equal(error.status, 409)
  assert.equal(error.message, '资料已变化')
  assert.equal(error.data.type, 'DATA_CHANGED')
  assert.equal(error.data.currentRevision, 2)
  assert.equal(error.data.differences.length, 1)
})

test('guests keep the local path, never call the API and dedupe by identity without years', async () => {
  const local = newStore()
  assert.equal(local.add(ref('A', 2026)), '')
  assert.equal(local.add(ref('A', 2025)), '该招生条目已在对比中。')
  assert.equal(local.status, 'local')
  assert.equal(calls, 0)
  const saved = JSON.parse(localStorage.getItem('xiaoyi-comparison-v1-guest'))
  assert.equal(saved.selected.length, 1)
  assert.equal(identityKey(saved.selected[0]), identityKey(ref('A')))
  local.remove(ref('A', 2025))
  assert.equal(local.selected.length, 0)
})

test('login loads the account state and a late response from the previous account never lands', async () => {
  const late = deferred()
  respond = config => config.headers.Authorization === 'Bearer token-1' ? late.promise : state([ref('B')], 3)
  account(1)
  newStore()
  account(2)
  await settle()
  assert.equal(store.selected[0].majorId, 'B')
  assert.equal(store.revision, 3)
  late.resolve(state([ref('A')], 9))
  await settle()
  assert.equal(store.selected[0].majorId, 'B')
  assert.equal(store.revision, 3)
})

test('autosave carries baseRevision and only reports saved after acknowledgement', async () => {
  const writes = []
  respond = config => {
    if (config.method === 'GET') return config.url === '/comparison/current' ? state([], 2) : []
    writes.push(config.data)
    return { selected: config.data.selected, revision: config.data.baseRevision + 1, updatedAt: null, validation: [] }
  }
  account(7)
  newStore()
  await settle()
  assert.equal(store.status, 'saved')
  assert.equal(store.lastSyncedAt, null)
  store.add(ref('A'))
  assert.equal(store.status, 'pending')
  await store.flush()
  assert.equal(writes.length, 1)
  assert.equal(writes[0].baseRevision, 2)
  assert.equal(store.revision, 3)
  assert.equal(store.status, 'saved')
  assert.ok(store.lastSyncedAt)
})

test('a late success response cannot clear edits made while saving', async () => {
  const first = deferred()
  const writes = []
  respond = config => {
    if (config.method === 'GET') return config.url === '/comparison/current' ? state([], 0) : []
    writes.push(config.data)
    if (writes.length === 1) return first.promise
    return { selected: config.data.selected, revision: config.data.baseRevision + 1, updatedAt: null, validation: [] }
  }
  account(8)
  newStore()
  await settle()
  store.add(ref('A'))
  const saving = store.flush()
  await settle(4)
  store.add(ref('B'))
  first.resolve({ selected: [ref('A')], revision: 1, updatedAt: null, validation: [] })
  await saving
  assert.equal(store.selected.length, 2)
  assert.equal(store.status, 'saved')
  assert.equal(writes.length, 2)
  assert.equal(writes[1].baseRevision, 1)
  assert.equal(writes[1].selected.length, 2)
})

test('revision conflicts pause autosave and expose use-local, use-cloud, reselect and repeat conflicts', async () => {
  const writes = []
  let mode = 'conflict'
  respond = config => {
    if (config.method === 'GET') return config.url === '/comparison/current' ? state([ref('A')], 1) : []
    if (config.method === 'PUT') {
      writes.push(config.data)
      if (mode === 'conflict') throw { status: 409, data: { type: 'REVISION_CONFLICT', clientKey: null, currentRevision: 2, current: state([ref('B')], 2), differences: [] } }
      if (mode === 'conflict2') throw { status: 409, data: { type: 'REVISION_CONFLICT', clientKey: null, currentRevision: 3, current: state([ref('B')], 3), differences: [] } }
      if (mode === 'conflict3') throw { status: 409, data: { type: 'REVISION_CONFLICT', clientKey: null, currentRevision: 4, current: state([ref('B')], 4), differences: [] } }
      return { selected: config.data.selected, revision: config.data.baseRevision + 1, updatedAt: null, validation: [] }
    }
    throw new Error(`unexpected ${config.method} ${config.url}`)
  }
  account(9)
  newStore()
  await settle()
  store.add(ref('C'))
  await store.flush()
  assert.equal(store.status, 'conflict')
  assert.equal(store.conflict.revision, 2)
  assert.equal(store.conflict.cloud.selected[0].majorId, 'B')
  assert.equal(store.selected.length, 2)
  assert.ok(store.selected.some(item => item.majorId === 'C'))

  store.reselect()
  assert.equal(store.conflict.reviewing, true)
  assert.ok(store.selected.some(item => item.majorId === 'C'))

  store.useCloud()
  assert.equal(store.status, 'saved')
  assert.equal(store.selected[0].majorId, 'B')
  assert.equal(store.revision, 2)
  assert.equal(store.conflict, null)
  assert.equal(store.lastSyncedAt, null)

  mode = 'conflict2'
  store.add(ref('D'))
  await store.flush()
  assert.equal(store.status, 'conflict')
  assert.equal(store.conflict.revision, 3)
  assert.equal(store.lastSyncedAt, null)

  // 使用本机提交期间云端再次变化：仍进入冲突，不会无条件覆盖。
  mode = 'conflict3'
  await store.useLocal()
  assert.equal(store.status, 'conflict')
  assert.equal(store.conflict.revision, 4)
  assert.equal(store.lastSyncedAt, null)

  mode = 'ok'
  await store.useLocal()
  assert.equal(writes.at(-1).baseRevision, 4)
  assert.ok(writes.at(-1).selected.some(item => item.majorId === 'D'))
  assert.equal(store.status, 'saved')
  assert.equal(store.revision, 5)
  assert.ok(store.lastSyncedAt)
})

test('deleted schemes are reported and can be saved under a new client key', async () => {
  let deletedKey = null
  respond = config => {
    if (config.method === 'GET') return config.url === '/comparison/current' ? state([], 0) : []
    if (config.method === 'POST') {
      if (!deletedKey) {
        deletedKey = config.data.clientKey
        throw { status: 409, data: { type: 'DELETED', clientKey: deletedKey, currentRevision: 3, current: null, differences: [] } }
      }
      return serverScheme(config.data)
    }
    throw new Error(`unexpected ${config.method} ${config.url}`)
  }
  account(10)
  newStore()
  await settle()
  store.add(ref('A'))
  assert.equal(store.save('旧方案'), true)
  await store.flush()
  const id = deletedKey
  assert.equal(store.schemeConflicts[id].type, 'DELETED')
  store.viewDeletedScheme(id)
  assert.match(store.notice, /删除/)
  store.saveAsNewScheme(id)
  await store.flush()
  assert.equal(store.schemes.length, 1)
  assert.notEqual(store.schemes[0].id, id)
  assert.equal(store.schemes[0].revision, 0)
  assert.equal(store.schemeConflicts[id], undefined)
})

test('owned legacy data migrates once and is verified by read-back', async () => {
  localStorage.setItem('xiaoyi-comparison-v1-5', JSON.stringify({
    selected: [ref('A')],
    schemes: [{ id: 'legacy-1', title: '旧方案', createdAt: '2026-01-02T03:04:05.000Z', entries: [ref('A')] }],
  }))
  let imported = false
  let requests = 0
  respond = config => {
    requests++
    if (config.method === 'GET' && config.url === '/comparison/current') return imported ? state([ref('A')], 1) : state([], 0)
    if (config.method === 'GET' && config.url === '/comparison/schemes') return imported ? [serverScheme({ clientKey: 'legacy-1', title: '旧方案', entries: [ref('A')], createdAt: '2026-01-02T03:04:05.000Z' })] : []
    if (config.method === 'PUT') { imported = true; return state(config.data.selected, 1) }
    if (config.method === 'POST') return serverScheme(config.data)
    throw new Error(`unexpected ${config.method} ${config.url}`)
  }
  account(5)
  newStore()
  await settle(30)
  assert.equal(store.migrationStatus, 'done')
  assert.match(store.migrationNotice, /迁移/)
  assert.ok(localStorage.getItem('xiaoyi-comparison-migrated-v1-5'))
  assert.ok(localStorage.getItem('xiaoyi-comparison-v1-5'))
  assert.equal(store.schemes.length, 1)
  // 迁移完成后再次登录不会重复询问或写入。
  const before = requests
  store.$dispose()
  setActivePinia(createPinia())
  account(5)
  newStore()
  await settle()
  assert.equal(store.migrationNotice, '')
  assert.equal(requests, before + 2)
})

test('unverified migration keeps the original draft and enters conflict', async () => {
  localStorage.setItem('xiaoyi-comparison-v1-6', JSON.stringify({ selected: [ref('A')], schemes: [] }))
  let imported = false
  respond = config => {
    if (config.method === 'GET' && config.url === '/comparison/current') return imported ? state([ref('B')], 1) : state([], 0)
    if (config.method === 'GET' && config.url === '/comparison/schemes') return []
    if (config.method === 'PUT') { imported = true; return state(config.data.selected, 1) }
    throw new Error(`unexpected ${config.method} ${config.url}`)
  }
  account(6)
  newStore()
  await settle(30)
  assert.equal(store.migrationStatus, 'conflict')
  assert.equal(localStorage.getItem('xiaoyi-comparison-migrated-v1-6'), null)
  assert.ok(localStorage.getItem('xiaoyi-comparison-v1-6'))
  assert.equal(store.status, 'conflict')
  assert.equal(store.selected[0].majorId, 'A')
  assert.equal(store.conflict.cloud.selected[0].majorId, 'B')
})

test('stale entries are marked, block autosave and only change after explicit confirmation', async () => {
  const validation = [{
    position: 0, original: ref('A', 2025), status: 'STALE', current: ref('A', 2026),
    differences: [{ field: 'dataYear', submitted: 2025, current: 2026, reason: 'YEAR_NOT_RECORDED' }],
  }]
  const writes = []
  respond = config => {
    if (config.method === 'GET') return config.url === '/comparison/current' ? state([ref('A', 2025)], 1, validation) : []
    writes.push(config.data)
    return { selected: config.data.selected, revision: config.data.baseRevision + 1, updatedAt: null, validation: [] }
  }
  account(11)
  newStore()
  await settle()
  assert.equal(store.status, 'stale')
  assert.ok(store.validationAt(0))
  assert.match(store.staleReason(0), /年份/)
  await store.flush()
  assert.equal(writes.length, 0)
  await store.confirmStale()
  assert.equal(writes.length, 1)
  assert.equal(writes[0].selected[0].dataYear, 2026)
  assert.equal(store.status, 'saved')
})

test('an empty unsaved comparison draft survives reload and submits the removal instead of restoring cloud entries',async()=>{
  localStorage.setItem('xiaoyi-comparison-draft-v1-107',JSON.stringify({selected:[],baseRevision:7,status:'error',validations:[],conflict:null}))
  const writes=[]
  respond=config=>{
    if(config.method==='GET')return config.url==='/comparison/current'?state([ref('A')],7):[]
    writes.push(config.data);return state(config.data.selected,8)
  }
  account(107);newStore();await settle();assert.equal(store.selected.length,0)
  await store.flush();assert.equal(writes.length,1);assert.deepEqual(writes[0].selected,[]);assert.equal(writes[0].baseRevision,7)
})

test('a pending named comparison is restored as a retryable draft after reload',async()=>{
  const draft={id:'pending-name',title:'本机方案',createdAt:'2026-05-01T00:00:00Z',entries:[ref('A')],revision:null,pending:true}
  localStorage.setItem('xiaoyi-comparison-scheme-draft-v1-108',JSON.stringify({schemes:[draft],conflicts:{}}))
  respond=config=>{
    if(config.method==='POST')return serverScheme(config.data)
    return config.url==='/comparison/current'?state():[]
  }
  account(108);newStore();await settle()
  assert.equal(store.schemes[0].pending,false);assert.ok(store.schemes[0].error)
  store.retryScheme(draft.id);await store.flush();assert.equal(store.schemes[0].revision,0);assert.ok(!store.schemes[0].error)
})
