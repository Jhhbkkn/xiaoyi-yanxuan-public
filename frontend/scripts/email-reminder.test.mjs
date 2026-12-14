import { after, beforeEach, test } from 'node:test'
import assert from 'node:assert/strict'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'
class Storage {
  values = new Map()
  blocked = false
  getItem(key) { if(this.blocked) throw new Error('blocked'); return this.values.get(key) ?? null }
  setItem(key, value) { if(this.blocked) throw new Error('blocked'); this.values.set(key, String(value)) }
  removeItem(key) { this.values.delete(key) }
  clear() { this.values.clear(); this.blocked = false }
}
globalThis.localStorage = new Storage()
globalThis.sessionStorage = new Storage()
const root = fileURLToPath(new URL('../', import.meta.url))
const server = await createServer({ configFile:false, root, appType:'custom', resolve:{alias:{'@':fileURLToPath(new URL('../src',import.meta.url))}}, server:{middlewareMode:true,hmr:false}, optimizeDeps:{noDiscovery:true} })
const { auth } = await server.ssrLoadModule('/src/stores/auth.ts')
const { createPinia } = await server.ssrLoadModule('pinia')
const { useEmailReminderStore } = await server.ssrLoadModule('/src/stores/emailReminder.ts')
const originalFetch = globalThis.fetch
let store, respond
const flush = () => new Promise(resolve => setImmediate(resolve))
const account = id => { auth.token=`token-${id}`; auth.user={id,username:`user-${id}`,roles:['USER']} }
const status = (email=null,emailVerified=false) => ({email,emailVerified,mailReady:true})
const response = data => ({ok:true,status:200,json:async()=>({success:true,data})})
const deferred = () => { let resolve; const promise=new Promise(r=>resolve=r); return {promise,resolve} }
beforeEach(()=>{
  store?.$dispose(); auth.token=''; auth.user=null; localStorage.clear(); sessionStorage.clear()
  respond=()=>{throw new Error('Unexpected request')}
  globalThis.fetch=(...args)=>respond(...args)
  store=useEmailReminderStore(createPinia())
})
after(async()=>{store.$dispose();auth.token='';auth.user=null;globalThis.fetch=originalFetch;await server.close()})
test('guests are never prompted or checked; phone login is not blocked by optional email status',async()=>{
  assert.equal(store.shouldPrompt,false)
  let calls=0;respond=async()=>{calls++;return response(status())}
  account(101);await flush()
  assert.equal(calls,1);assert.equal(store.shouldPrompt,true);assert.equal(auth.user.id,101);assert.equal(auth.token,'token-101')
})
test('later persists per account and leaves the profile reminder active across new store sessions',async()=>{
  respond=async()=>response(status());account(102);await flush();store.dismiss()
  assert.equal(store.shouldPrompt,false);assert.equal(store.needsVerification,true)
  assert.equal(localStorage.getItem('xiaoyi-email-reminder-v1:102'),'later')
  store.$dispose();store=useEmailReminderStore(createPinia());await flush()
  assert.equal(store.shouldPrompt,false);assert.equal(store.needsVerification,true)
  account(103);await flush();assert.equal(store.shouldPrompt,true)
})
test('a filled email still needs verification; verified accounts stop showing either reminder',async()=>{
  respond=async()=>response(status('pending@example.test',false));account(104);await flush()
  assert.equal(store.needsVerification,true);assert.equal(store.shouldPrompt,true)
  respond=async()=>response(status('pending@example.test',true));await store.refresh()
  assert.equal(store.needsVerification,false);assert.equal(store.shouldPrompt,false)
})
test('late replies for the old account cannot change the current account’s status',async()=>{
  const old=deferred();respond=(_path,options)=>options.headers.Authorization==='Bearer token-105'?old.promise:Promise.resolve(response(status('new@example.test',true)))
  account(105);account(106);await flush();old.resolve(response(status()));await flush()
  assert.equal(store.status.email,'new@example.test');assert.equal(store.shouldPrompt,false);assert.equal(store.loading,false)
  auth.user=null;auth.token='';assert.equal(store.status,null);assert.equal(store.needsVerification,false)
})
test('failed status requests keep login usable and can be retried without guessing email state',async()=>{
  respond=async()=>{throw new Error('offline')};account(107);await flush()
  assert.equal(auth.user.id,107);assert.equal(store.status,null);assert.equal(store.shouldPrompt,false);assert.match(store.error,/暂时无法/)
  respond=async()=>response(status());await store.refresh();assert.equal(store.error,'');assert.equal(store.shouldPrompt,true)
})
test('blocked browser storage still allows dismissal and keeps the profile reminder',async()=>{
  localStorage.blocked=true;respond=async()=>response(status());account(108);await flush();store.dismiss()
  assert.equal(store.shouldPrompt,false);assert.equal(store.needsVerification,true)
  account(109);await flush();assert.equal(store.shouldPrompt,true)
  account(108);await flush();assert.equal(store.shouldPrompt,false)
})
test('the global prompt and profile share one in-flight status request',async()=>{
  const pending=deferred();let calls=0;respond=()=>{calls++;return pending.promise};account(110)
  const refresh=store.refresh();assert.equal(calls,1);assert.equal(store.shouldPrompt,false)
  pending.resolve(response(status()));await refresh;assert.equal(store.shouldPrompt,true);assert.equal(store.loading,false)
})
