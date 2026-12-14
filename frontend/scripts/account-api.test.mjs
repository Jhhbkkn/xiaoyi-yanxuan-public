import { after, beforeEach, test } from 'node:test'
import assert from 'node:assert/strict'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'
class MemoryStorage { values=new Map();getItem(k){return this.values.get(k)??null}setItem(k,v){this.values.set(k,String(v))}removeItem(k){this.values.delete(k)}clear(){this.values.clear()} }
globalThis.localStorage=new MemoryStorage();globalThis.sessionStorage=new MemoryStorage()
const root=fileURLToPath(new URL('../',import.meta.url))
const server=await createServer({configFile:false,root,appType:'custom',resolve:{alias:{'@':fileURLToPath(new URL('../src',import.meta.url))}},server:{middlewareMode:true,hmr:false},optimizeDeps:{noDiscovery:true}})
const {auth}=await server.ssrLoadModule('/src/stores/auth.ts')
const {accountApi}=await server.ssrLoadModule('/src/api/modules/operations.ts')
const originalFetch=globalThis.fetch
const response=(status,data,message)=>({ok:status===200,status,json:async()=>({success:status===200,data,message})})
beforeEach(()=>{auth.token='';auth.user=null;localStorage.clear();sessionStorage.clear()})
after(async()=>{globalThis.fetch=originalFetch;await server.close()})
test('account forms send JSON and current authorization only for the current request',async()=>{
 auth.token='test-token';let seen
 globalThis.fetch=async(path,options)=>{seen={path,options};return response(200,{emailVerified:false})}
 assert.deepEqual(await accountApi('account/verify-email',{email:'a@example.test',password:'test-only'}),{emailVerified:false})
 assert.equal(seen.path,'/api/account/verify-email');assert.equal(seen.options.method,'POST');assert.equal(seen.options.headers.Authorization,'Bearer test-token')
 assert.equal(JSON.parse(seen.options.body).email,'a@example.test')
})
test('expired login clears both persistence modes and never reports success',async()=>{
 auth.token='old';auth.user={id:1,roles:['USER']};localStorage.setItem('xiaoyi-auth-token','old');sessionStorage.setItem('xiaoyi-auth-token','old')
 globalThis.fetch=async()=>response(401,null,'请重新登录')
 await assert.rejects(accountApi('account/security'),/请重新登录/);assert.equal(auth.token,'');assert.equal(auth.user,null);assert.equal(localStorage.getItem('xiaoyi-auth-token'),null);assert.equal(sessionStorage.getItem('xiaoyi-auth-token'),null)
})
test('late unauthorized replies cannot sign out a newly logged-in account',async()=>{
 auth.token='one';let resolve;globalThis.fetch=()=>new Promise(r=>resolve=r)
 const request=accountApi('account/security');auth.token='two';auth.user={id:2,roles:['USER']};resolve(response(401,null,'旧登录已过期'))
 await assert.rejects(request,/旧登录/);assert.equal(auth.token,'two');assert.equal(auth.user.id,2)
})
test('late successful replies cannot display another account’s security data',async()=>{
 auth.token='one';let resolve;globalThis.fetch=()=>new Promise(r=>resolve=r)
 const request=accountApi('account/security');auth.token='two';resolve(response(200,{email:'one@example.test'}))
 await assert.rejects(request,/账号已变化/)
})
test('failed responses and unreadable replies remain errors rather than success notices',async()=>{
 globalThis.fetch=async()=>response(429,null,'请稍后重试');await assert.rejects(accountApi('account/forgot-password',{email:'a@example.test'}),/稍后/)
 globalThis.fetch=async()=>({ok:false,status:503,json:async()=>{throw new Error('bad response')}});await assert.rejects(accountApi('feedback'),/请求未完成/)
})
