import { after, beforeEach, test } from 'node:test'
import assert from 'node:assert/strict'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'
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
const server = await createServer({ configFile:false, root, appType:'custom', resolve:{alias:{'@':fileURLToPath(new URL('../src',import.meta.url))}},server:{middlewareMode:true,hmr:false}, optimizeDeps:{noDiscovery:true} })
const { http } = await server.ssrLoadModule('/src/api/http.ts')
const { auth } = await server.ssrLoadModule('/src/stores/auth.ts')
const { createPinia, setActivePinia } = await server.ssrLoadModule('pinia')
const { useFavoritesStore } = await server.ssrLoadModule('/src/stores/favorites.ts')
setActivePinia(createPinia())
const favorites = useFavoritesStore(createPinia())
let respond
http.request = async config => ({data:{success:true,data:await respond(config)}})
const flush = () => new Promise(resolve=>setImmediate(resolve))
const blank = () => ({schools:[],majors:[]})
const account = id => { auth.token=`token-${id}`;auth.user={id,username:`user-${id}`,roles:['USER']} }
const deferred = () => {let resolve;const promise=new Promise(done=>{resolve=done});return {promise,resolve}}
beforeEach(()=>{auth.user=null;auth.token='';localStorage.clear();respond=()=>{throw new Error('Unexpected request')}})
after(async()=>{auth.user=null;favorites.$dispose();await server.close()})

test('guests never load or mutate account favorites; legacy favorites are not assigned automatically',async()=>{
  let calls=0;respond=()=>{calls++;return blank()}
  localStorage.setItem('xiaoyi-preview-favorite-schools','["旧大学"]')
  assert.equal(await favorites.toggle('甲大学'),false)
  assert.equal(calls,0)
  account(1);await flush()
  assert.equal(calls,1)
  assert.deepEqual(favorites.schools,[])
  assert.equal(favorites.legacyCount,1)
  assert.equal(localStorage.getItem('xiaoyi-preview-favorite-schools'),'["旧大学"]')
})
test('writes wait for acknowledgement, block repeated clicks, and preserve data on failure',async()=>{
  respond=()=>blank();account(1);await flush()
  const pending=deferred();let writes=0
  respond=config=>{assert.equal(config.method,'PUT');assert.equal(config.headers.Authorization,'Bearer token-1');writes++;return pending.promise}
  const saved=favorites.toggle('甲大学')
  assert.deepEqual(favorites.schools,[])
  assert.equal(await favorites.toggle('甲大学'),false);assert.equal(writes,1)
  pending.resolve({schools:['甲大学'],majors:[]})
  assert.equal(await saved,true)
  respond=config=>{assert.equal(config.method,'DELETE');throw {status:503,message:'网络中断'}}
  assert.equal(await favorites.toggle('甲大学'),false)
  assert.deepEqual(favorites.schools,['甲大学']);assert.match(favorites.error,/网络中断/)
  respond=()=>blank();assert.equal(await favorites.toggle('甲大学'),true)
  assert.deepEqual(favorites.schools,[])
})
test('late reads and writes never restore another account after switching or logging out',async()=>{
  const old=deferred();respond=c=>c.headers.Authorization==='Bearer token-1'?old.promise:{schools:['乙大学'],majors:[]}
  account(1);account(2);await flush();old.resolve({schools:['甲大学'],majors:[]});await flush()
  assert.deepEqual(favorites.schools,['乙大学'])
  const write=deferred();respond=c=>c.method==='PUT'?write.promise:blank()
  const pending=favorites.toggle('另一大学');auth.user=null;auth.token=''
  write.resolve({schools:['乙大学','另一大学'],majors:[]})
  assert.equal(await pending,false);assert.deepEqual(favorites.schools,[]);assert.equal(favorites.saving,false)
})
test('failed initial reads can be retried; expired login does not report success',async()=>{
  respond=()=>{throw {status:503,message:'读取失败'}};account(1);await flush()
  assert.equal(favorites.loaded,false);assert.match(favorites.error,/读取失败/)
  respond=()=>blank();await favorites.load();assert.equal(favorites.loaded,true)
  respond=()=>{throw {status:401}};assert.equal(await favorites.toggle('甲大学'),false)
  assert.match(favorites.error,/登录已过期/);assert.deepEqual(favorites.schools,[])
})
test('explicit legacy imports preserve originals, skip missing targets and allow retry after partial failure',async()=>{
  const original='["甲大学","乙大学"]'
  localStorage.setItem('xiaoyi-preview-favorite-schools',original)
  localStorage.setItem('xiaoyi-preview-favorite-majors','[{"school":"甲大学","id":"OLD","name":"旧专业"}]')
  respond=()=>blank();account(1);await flush()
  let fail=true
  respond=config=>{
    if(config.params.recordId)throw {status:404,message:'已失效'}
    if(config.params.school==='乙大学'&&fail)throw {status:503,message:'暂时中断'}
    return {schools:config.params.school==='甲大学'?['甲大学']:['甲大学','乙大学'],majors:[]}
  }
  await favorites.importLegacy()
  assert.match(favorites.error,/已同步 1 条/);assert.deepEqual(favorites.schools,['甲大学'])
  fail=false;await favorites.importLegacy()
  assert.deepEqual(favorites.schools,['甲大学','乙大学']);assert.match(favorites.notice,/1 条资料已失效/)
  assert.equal(localStorage.getItem('xiaoyi-preview-favorite-schools'),original)
})
