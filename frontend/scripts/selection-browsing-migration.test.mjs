import { after, beforeEach, test } from 'node:test'
import assert from 'node:assert/strict'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'
import { createPinia, setActivePinia } from 'pinia'

class MemoryStorage {
  values = new Map()
  getItem(key) { return this.values.get(key) ?? null }
  setItem(key, value) { this.values.set(key, String(value)) }
  removeItem(key) { this.values.delete(key) }
  clear() { this.values.clear() }
}
globalThis.localStorage = new MemoryStorage()
globalThis.sessionStorage = new MemoryStorage()
const root = fileURLToPath(new URL('../', import.meta.url))
const server = await createServer({ configFile: false, root, appType: 'custom', resolve: { alias: { '@': fileURLToPath(new URL('../src', import.meta.url)) } }, server: { middlewareMode: true, hmr: false }, optimizeDeps: { noDiscovery: true } })
const { http } = await server.ssrLoadModule('/src/api/http.ts')
const { auth } = await server.ssrLoadModule('/src/stores/auth.ts')
const { useSelectionSchemesStore } = await server.ssrLoadModule('/src/stores/selectionSchemes.ts')
const { useBrowsingStore } = await server.ssrLoadModule('/src/stores/browsing.ts')
const { useGuestMigrationStore } = await server.ssrLoadModule('/src/stores/guestMigration.ts')
const { useComparisonStore } = await server.ssrLoadModule('/src/stores/comparison.ts')
after(() => server.close())

const tick = () => new Promise(resolve => setTimeout(resolve, 0))
const settle = async (times = 20) => { for (let i = 0; i < times; i++) await tick() }
const deferred = () => { let resolve; const promise = new Promise(done => { resolve = done }); return { promise, resolve } }
const account = id => { auth.token = `token-${id}`; auth.user = { id, username: `user-${id}`, roles: ['USER'] } }
const plan = (id = 'plan-1') => ({ id, createdAt: '2026-05-01T00:00:00.000Z', form: { targetMajor: ['计算机技术'], examYear: 2026, targetRegion: ['北京'] }, candidates: [{}, {}, {}] })
const form = plan().form
const selectionServer = body => ({ clientKey: body.clientKey, title: body.title, form: body.form, count: body.count, revision: 0, createdAt: body.createdAt, updatedAt: body.createdAt })
const emptyState = { selected: [], revision: 0, updatedAt: null, validation: [] }
const browseItem = body => ({ itemKey: body.itemKey, school: body.school, majorId: body.majorId ?? null, major: body.major ?? null, viewedAt: body.viewedAt })

function base(config) {
  if (config.method === 'GET' && config.url === '/comparison/current') return emptyState
  if (config.method === 'GET' && config.url === '/comparison/schemes') return []
  if (config.method === 'GET' && config.url === '/selection-schemes') return []
  if (config.method === 'GET' && config.url === '/browsing') return { records: [], clearedAt: null, dropped: null }
  if (config.method === 'GET' && config.url === '/workspace/meta') return { minDataYear: 2026, browsingLimit: 100, maxComparisonEntries: 4, maxComparisonSchemes: 12, maxSelectionSchemes: 8 }
  throw new Error(`unexpected ${config.method} ${config.url}`)
}

let respond = base
let stores = []
beforeEach(() => {
  stores.forEach(store => store.$dispose())
  stores = []
  auth.user = null; auth.token = ''; localStorage.clear(); sessionStorage.clear()
  setActivePinia(createPinia())
  respond = base
  http.request = async config => ({ data: { success: true, data: await respond(config) } })
})
function create(store) { const value = store(); stores.push(value); return value }

test('selection schemes stay local for guests and call the account API only when signed in', async () => {
  let calls = 0
  respond = config => { calls++; return base(config) }
  const schemes = create(useSelectionSchemesStore)
  assert.equal(schemes.statusText, '仅存本机')
  assert.equal(schemes.save(plan()), true)
  assert.equal(calls, 0)
  assert.equal(JSON.parse(localStorage.getItem('xiaoyi-selection-schemes-v2-guest')).length, 1)

  localStorage.clear()
  respond = config => {
    if (config.method === 'POST' && config.url === '/selection-schemes') return selectionServer(config.data)
    return base(config)
  }
  account(21)
  setActivePinia(createPinia())
  const accountSchemes = create(useSelectionSchemesStore)
  await settle()
  assert.equal(accountSchemes.status, 'saved')
  accountSchemes.save(plan('plan-2'))
  await settle()
  assert.equal(accountSchemes.schemes[0].revision, 0)
  assert.ok(!accountSchemes.schemes[0].pending)
})

test('a late selection read from the previous account cannot land', async () => {
  const late = deferred()
  respond = config => config.headers.Authorization === 'Bearer token-1' ? late.promise : base(config)
  account(1)
  create(useSelectionSchemesStore)
  account(2)
  await settle()
  late.resolve([selectionServer({ clientKey: 'old', title: '旧方案', form, count: 1, createdAt: '2026-01-01T00:00:00.000Z', revision: 3 })])
  await settle()
  assert.equal(stores[0].schemes.length, 0)
})

test('selection conflicts offer use-local with the latest revision, use-cloud and reselect', async () => {
  const writes = []
  const cloud = selectionServer({ clientKey: 'plan-1', title: '云端方案', form, count: 2, createdAt: '2026-01-01T00:00:00.000Z' })
  respond = config => {
    if (config.method === 'POST' && config.url === '/selection-schemes') throw { status: 409, data: { type: 'REVISION_CONFLICT', currentRevision: 2, current: { ...cloud, revision: 2 }, differences: [] } }
    if (config.method === 'PUT') { writes.push(config.data); return { ...cloud, clientKey: decodeURIComponent(config.url.split('/').pop()), title: config.data.title, count: config.data.count, revision: config.data.baseRevision + 1 } }
    return base(config)
  }
  account(4)
  const schemes = create(useSelectionSchemesStore)
  await settle()
  schemes.save(plan())
  await settle()
  assert.equal(schemes.status, 'conflict')
  assert.equal(schemes.conflicts['plan-1'].revision, 2)
  schemes.reselect('plan-1')
  assert.equal(schemes.conflicts['plan-1'].reviewing, true)
  schemes.useCloud('plan-1')
  assert.equal(schemes.schemes[0].count, 2)
  assert.equal(schemes.conflicts['plan-1'], undefined)

  schemes.save(plan('plan-3'))
  await settle()
  assert.equal(schemes.conflicts['plan-3'].revision, 2)
  await schemes.useLocal('plan-3')
  assert.equal(writes.at(-1).baseRevision, 2)
  assert.equal(schemes.schemes.find(item => item.id === 'plan-3').count, 3)
})

test('browsing visits upsert by stable item key and clearing ignores late responses', async () => {
  const first = deferred()
  const listing = items => ({ records: items.map(browseItem), clearedAt: null, dropped: null })
  respond = config => {
    if (config.method === 'PUT' && config.url === '/browsing') {
      if (config.data.itemKey === 'major:A') return first.promise
      return listing([config.data])
    }
    if (config.method === 'DELETE' && config.url === '/browsing') return { clearedAt: '2026-05-02T00:00:00.000Z' }
    return base(config)
  }
  account(5)
  const browsing = create(useBrowsingStore)
  await settle()
  browsing.visit({ school: '测试大学', majorId: 'A', major: '计算机技术' })
  await settle(4)
  assert.equal(browsing.status, 'pending')
  browsing.clear()
  await settle(4)
  assert.equal(browsing.records.length, 0)
  first.resolve(listing([{ itemKey: 'major:A', school: '测试大学', majorId: 'A', major: '计算机技术', viewedAt: '2026-05-01T00:00:00.000Z' }]))
  await settle()
  assert.equal(browsing.records.length, 0)
  browsing.visit({ school: '测试大学', majorId: 'B', major: '软件工程' })
  await settle()
  assert.deepEqual(browsing.records.map(item => item.itemKey), ['major:B'])
})

test('guest migration asks once, remembers refusal, and keeps a manual entry', async () => {
  localStorage.setItem('xiaoyi-selection-schemes-v2-guest', JSON.stringify([{ id: 'g1', createdAt: '2026-01-01T00:00:00.000Z', form, count: 1 }]))
  account(6)
  const migration = create(useGuestMigrationStore)
  create(useSelectionSchemesStore); create(useBrowsingStore); create(useComparisonStore)
  await settle()
  assert.equal(migration.open, true)
  migration.skip()
  assert.equal(migration.open, false)
  assert.ok(localStorage.getItem('xiaoyi-guest-migration-asked-v1-6'))

  stores.forEach(store => store.$dispose())
  stores = []
  setActivePinia(createPinia())
  const again = create(useGuestMigrationStore)
  await settle()
  assert.equal(again.open, false)
  again.manual()
  assert.equal(again.open, true)
})

test('successful guest import records claims, verifies read-back and preserves sources and backups', async () => {
  localStorage.setItem('xiaoyi-selection-schemes-v2-guest', JSON.stringify([{ id: 'g1', createdAt: '2026-01-01T00:00:00.000Z', form, count: 1 }]))
  localStorage.setItem('xiaoyi-browsing-history', JSON.stringify([{ school: '测试大学', majorId: 'A', major: '计算机技术', viewedAt: '2026-04-01T00:00:00.000Z' }]))
  const created = []
  const visited = []
  const listing = () => ({ records: visited.map(browseItem), clearedAt: null, dropped: null })
  respond = config => {
    if (config.method === 'POST' && config.url === '/selection-schemes') { created.push(config.data); return selectionServer(config.data) }
    if (config.method === 'PUT' && config.url === '/browsing') { visited.push(config.data); return listing() }
    if (config.method === 'GET' && config.url === '/selection-schemes') return created.map(selectionServer)
    if (config.method === 'GET' && config.url === '/browsing') return listing()
    return base(config)
  }
  account(7)
  const migration = create(useGuestMigrationStore)
  create(useSelectionSchemesStore); create(useBrowsingStore); create(useComparisonStore)
  await settle()
  assert.equal(migration.open, true)
  migration.decisions.comparison = false
  await migration.importSelected()
  assert.ok(localStorage.getItem('xiaoyi-selection-schemes-v2-guest'))
  assert.ok([...localStorage.values.keys()].some(key=>key.startsWith('xiaoyi-migration-backup-v1:')))
  assert.ok(localStorage.getItem('xiaoyi-browsing-history'))
  const claims = JSON.parse(localStorage.getItem('xiaoyi-guest-migration-claimed-v1'))
  assert.equal(claims.selection, 7)
  assert.equal(claims.browsing, 7)
  assert.ok(localStorage.getItem('xiaoyi-guest-migration-asked-v1-7'))
})

test('a claim is never re-offered to another account', async () => {
  localStorage.setItem('xiaoyi-guest-migration-claimed-v1', JSON.stringify({ selection: 8 }))
  localStorage.setItem('xiaoyi-selection-schemes-v2-guest', JSON.stringify([{ id: 'g1', createdAt: '2026-01-01T00:00:00.000Z', form, count: 1 }]))
  account(9)
  const migration = create(useGuestMigrationStore)
  create(useSelectionSchemesStore); create(useBrowsingStore); create(useComparisonStore)
  await settle()
  assert.equal(migration.open, false)
})

test('failed verification keeps the guest source and does not record a claim', async () => {
  localStorage.setItem('xiaoyi-selection-schemes-v2-guest', JSON.stringify([{ id: 'g1', createdAt: '2026-01-01T00:00:00.000Z', form, count: 1 }]))
  respond = config => {
    if (config.method === 'POST' && config.url === '/selection-schemes') return selectionServer(config.data)
    // 回读故意返回空列表：核对失败，不得清理来源。
    if (config.method === 'GET' && config.url === '/selection-schemes') return []
    return base(config)
  }
  account(10)
  const migration = create(useGuestMigrationStore)
  create(useSelectionSchemesStore); create(useBrowsingStore); create(useComparisonStore)
  await settle()
  migration.decisions.comparison = false
  migration.decisions.browsing = false
  await migration.importSelected()
  assert.ok(localStorage.getItem('xiaoyi-selection-schemes-v2-guest'))
  const claims = JSON.parse(localStorage.getItem('xiaoyi-guest-migration-claimed-v1') || '{}')
  assert.equal(claims.selection, undefined)
})

test('guest comparison data is imported and verified while preserving its source', async () => {
  localStorage.setItem('xiaoyi-comparison-v1-guest', JSON.stringify({
    selected: [{ school: '测试大学', college: '测试学院', campus: '测试校区', majorId: 'A', dataYear: 2026, planYear: 2027 }],
    schemes: [],
  }))
  let imported = false
  respond = config => {
    if (config.method === 'GET' && config.url === '/comparison/current') return imported ? { selected: [{ school: '测试大学', college: '测试学院', campus: '测试校区', majorId: 'A', dataYear: 2026, planYear: 2027 }], revision: 1, updatedAt: null, validation: [] } : emptyState
    if(config.url==='/workspace/import/precheck')return {results:[{status:'READY'}],summary:{}}
    if(config.url==='/workspace/import'){imported=true;return {results:[{status:'IMPORTED'}],summary:{}}}
    if (config.method === 'PUT' && config.url === '/comparison/current') { imported = true; return { selected: config.data.selected, revision: 1, updatedAt: null, validation: [] } }
    return base(config)
  }
  account(11)
  const migration = create(useGuestMigrationStore)
  create(useSelectionSchemesStore); create(useBrowsingStore); create(useComparisonStore)
  await settle()
  migration.decisions.selection = false
  migration.decisions.browsing = false
  await migration.importSelected()
  assert.ok(localStorage.getItem('xiaoyi-comparison-v1-guest'))
  const claims = JSON.parse(localStorage.getItem('xiaoyi-guest-migration-claimed-v1'))
  assert.equal(claims.comparison, 11)
})

test('failed browsing writes survive reload and retry resumes the write with its original revision', async () => {
  let offline = true, puts = 0
  respond = config => {
    if(config.url==='/browsing' && config.method==='GET') return {records:[],revision:4}
    if(config.url==='/browsing' && config.method==='PUT') {
      puts++; assert.equal(config.data.baseRevision,4)
      if(offline)throw new Error('offline')
      return {records:[browseItem(config.data)],revision:5}
    }
    return base(config)
  }
  account(101)
  let history=create(useBrowsingStore)
  await settle()
  history.visit({school:'测试大学',majorId:'A'})
  await settle()
  assert.equal(history.status,'error')
  history.$dispose();setActivePinia(createPinia())
  history=create(useBrowsingStore)
  await settle()
  assert.equal(history.records[0].majorId,'A')
  assert.equal(history.status,'error')
  offline=false;history.retry();await settle()
  assert.equal(history.status,'saved')
  assert.ok(puts>=3)
  assert.equal(JSON.parse(localStorage.getItem('xiaoyi-browsing-draft-v1-101')).operations.length,0)
})

test('visits made while initial browsing loads use the loaded revision without a false conflict', async () => {
  const loading=deferred();let baseRevision
  respond=config=>{
    if(config.url==='/browsing'&&config.method==='GET')return loading.promise
    if(config.url==='/browsing'&&config.method==='PUT'){baseRevision=config.data.baseRevision;return {records:[browseItem(config.data)],revision:10}}
    return base(config)
  }
  account(102);const history=create(useBrowsingStore)
  history.visit({school:'测试大学',majorId:'A'})
  loading.resolve({records:[],revision:9});await settle()
  assert.equal(baseRevision,9);assert.equal(history.status,'saved');assert.equal(history.records[0].majorId,'A')
})

test('a deleted browsing draft remains deleted across reload and a conflict never retries silently', async () => {
  const item={itemKey:'major:A',school:'测试大学',majorId:'A',viewedAt:'2026-11-01T00:00:00Z'}
  localStorage.setItem('xiaoyi-browsing-draft-v1-103',JSON.stringify({records:[],revision:2,operations:[{id:'delete-A',type:'delete',key:'major:A'}]}))
  let writes=0
  respond=config=>{
    if(config.url==='/browsing'&&config.method==='GET')return {records:[item],revision:3}
    if(config.method==='DELETE'){writes++;return {records:[],revision:4}}
    return base(config)
  }
  account(103);const history=create(useBrowsingStore);await settle()
  assert.equal(history.status,'conflict');assert.equal(history.records.length,0);assert.equal(writes,0)
  history.retry();await settle();assert.equal(writes,0)
  await history.useLocal();assert.equal(writes,1);assert.equal(history.status,'saved')
})

test('selection confirmation waits for server acknowledgement and failed drafts survive reload', async () => {
  const saving=deferred();let failed=false
  respond=config=>{
    if(config.method==='POST'&&config.url==='/selection-schemes')return failed?Promise.reject(new Error('offline')):saving.promise
    return base(config)
  }
  account(104);let schemes=create(useSelectionSchemesStore);await settle()
  let confirmed=false
  const result=schemes.saveConfirmed(plan('pending-plan')).then(value=>{confirmed=value;return value})
  await settle(3);assert.equal(confirmed,false);assert.equal(schemes.status,'pending')
  const pending=JSON.parse(localStorage.getItem('xiaoyi-selection-draft-v1-104')).schemes[0]
  saving.resolve(selectionServer({...pending,clientKey:pending.id,title:'测试'}))
  assert.equal(await result,true);assert.equal(schemes.status,'saved')
  failed=true;assert.equal(await schemes.saveConfirmed(plan('offline-plan')),false)
  schemes.$dispose();setActivePinia(createPinia());schemes=create(useSelectionSchemesStore);await settle()
  assert.ok(schemes.schemes.some(item=>item.id==='offline-plan'&&item.error))
  assert.equal(schemes.status,'error')
  respond=config=>config.method==='POST'?selectionServer(config.data):base(config)
  schemes.retry('offline-plan');await settle();assert.equal(schemes.status,'saved')
})

test('same-key owned selection migration keeps the local form for explicit use-local', async()=>{
  const localForm={...form,targetRegion:['上海']}
  localStorage.setItem('xiaoyi-selection-schemes-v2-105',JSON.stringify([{id:'owned',createdAt:'2026-05-01T00:00:00Z',form:localForm,count:3}]))
  const cloud={...selectionServer({clientKey:'owned',title:'云端',form,count:1,createdAt:'2026-05-01T00:00:00Z'}),revision:3}
  let submitted
  respond=config=>{
    if(config.method==='GET'&&config.url==='/selection-schemes')return [cloud]
    if(config.method==='POST')throw {status:409,data:{type:'REVISION_CONFLICT',currentRevision:3,current:cloud}}
    if(config.method==='PUT'){submitted=config.data;return {...cloud,...config.data,revision:4}}
    return base(config)
  }
  account(105);const schemes=create(useSelectionSchemesStore);await settle()
  assert.deepEqual(schemes.schemes[0].form.targetRegion,['上海'])
  await schemes.useLocal('owned');assert.deepEqual(submitted.form.targetRegion,['上海']);assert.equal(submitted.baseRevision,3)
})

test('historical comparison import requires explicit preserve-history and verifies original ordered references', async()=>{
  const old={school:'测试大学',college:'学院',campus:'校区',majorId:'old',dataYear:2025,planYear:2026}
  const source=JSON.stringify({selected:[old],schemes:[]})
  localStorage.setItem('xiaoyi-comparison-v1-guest',source)
  const difference={position:0,status:'STALE',original:old,current:{...old,dataYear:2026},differences:[{field:'dataYear',submitted:2025,current:2026}]}
  let imported=false;const modes=[]
  respond=config=>{
    if(config.url==='/workspace/import/precheck')return {results:[{category:'COMPARISON_CURRENT',clientKey:null,status:config.data.mode==='PRESERVE_HISTORY'?'READY':'DATA_CHANGED',differences:[difference]}],summary:{}}
    if(config.url==='/workspace/import'){modes.push(config.data.mode);imported=true;return {results:[{category:'COMPARISON_CURRENT',status:'IMPORTED'}],summary:{}}}
    if(config.url==='/comparison/current')return imported?{selected:[old],revision:1,validation:[difference]}:emptyState
    return base(config)
  }
  account(106);const comparison=create(useComparisonStore);await settle()
  assert.equal(await comparison.importGuestComparison(),'conflict');assert.equal(modes.length,0)
  assert.ok(comparison.importReview)
  await comparison.confirmHistoricalImport()
  assert.deepEqual(modes,['PRESERVE_HISTORY']);assert.equal(comparison.status,'stale')
  assert.equal(comparison.selected[0].dataYear,2025)
  assert.equal(localStorage.getItem('xiaoyi-comparison-v1-guest'),source)
  assert.equal(JSON.parse(localStorage.getItem('xiaoyi-guest-migration-claimed-v1')).comparison,106)
})
