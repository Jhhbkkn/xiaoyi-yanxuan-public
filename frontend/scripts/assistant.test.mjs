import { after, beforeEach, test } from 'node:test'
import assert from 'node:assert/strict'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'
import { createPinia, setActivePinia } from 'pinia'
class MemoryStorage {
  values = new Map()
  getItem(k) { return this.values.get(k) ?? null }
  setItem(k,v) { this.values.set(k,String(v)) }
  removeItem(k) { this.values.delete(k) }
  clear() { this.values.clear() }
}
globalThis.localStorage = new MemoryStorage(); globalThis.sessionStorage = new MemoryStorage()
const root = fileURLToPath(new URL('../',import.meta.url))
const server = await createServer({ configFile:false, root, appType:'custom', resolve:{alias:{'@':`${root}/src`}}, server:{middlewareMode:true,hmr:false,ws:false}, optimizeDeps:{noDiscovery:true} })
const { auth } = await server.ssrLoadModule('/src/stores/auth.ts')
const { useAssistantStore } = await server.ssrLoadModule('/src/stores/assistant.ts')
const { http } = await server.ssrLoadModule('/src/api/http.ts')
const { blankForm } = await server.ssrLoadModule('/src/features/recommendation/form.ts')
const { candidateEvidence, currentHistory, studyContext, evidenceRef, selectionPayload } = await server.ssrLoadModule('/src/features/assistant/context.ts')
after(()=>server.close())
beforeEach(()=> {
  auth.user=null;auth.token='';sessionStorage.clear();localStorage.clear();setActivePinia(createPinia())
  http.get=async()=>({data:{success:true,data:{ready:true,provider:'DeepSeek',model:'deepseek-flash',loginRequired:true}}})
})
const payload=()=>({scope:'comparison',step:4,question:'q',records:[],targetYear:null,study:{},history:[]})
const reply={answer:'依据原始资料回答 [TEST-1]',provider:'DeepSeek',model:'deepseek-flash',inputTokens:100,outputTokens:50,truncated:false,retrievedAt:'2026-11-22',evidence:[],warnings:['核对官方公告']}
function login(id=123) { auth.token='test-jwt';auth.user={id,username:'test',roles:['USER']} }
test('guests and unavailable-context fallbacks remain visibly labelled rules',async()=>{
  const store=useAssistantStore();http.post=()=>{throw new Error('must not call provider')}
  await store.ask('comparison','问题','条件','key',()=> '规则回答',payload())
  assert.equal(store.sessions.comparison[0].mode,'rules');assert.match(store.sessions.comparison[0].reason,/登录/)
  login();await store.ask('selection','填写问题','第一步','step1',()=> '填写说明',null)
  assert.equal(store.sessions.selection[0].answer,'填写说明');assert.equal(store.busy,false)
})
test('selection can chat before filling the form or generating candidates, across all steps',async()=>{
  login();const store=useAssistantStore();const requests=[]
  http.post=async(_url,body)=>{requests.push(body);return {data:{success:true,data:{...reply,answer:'可以呀，你现在最困惑的是什么？'}}}}
  const form=blankForm()
  for(const step of [1,2,3,4]) {
    if(step===2) form.targetRegion=['安徽']
    if(step===3) form.examYear='20'
    const body=selectionPayload(form,step,[],step===1?'我还没想好考什么学校':'那我该怎么准备？',store.sessions.selection)
    await store.ask('selection',body.question,`第${step}步`,`step${step}`,()=>{throw new Error('must use AI')},body)
    assert.equal(store.sessions.selection.at(-1).mode,'ai')
    assert.equal(store.sessions.selection.at(-1).state,'done')
    assert.equal(body.history.length,step-1)
    assert.equal(body.targetYear,null)
    assert.equal(body.study.examYear,'')
    assert.deepEqual(body.records,[])
  }
  assert.equal(requests.length,4)
  assert.deepEqual(requests[2].study.targetRegion,['安徽'])
  assert.equal(requests[3].history[0].context,'第1步')
})
test('shared pending state prevents a second request and preserves the submitted context',async()=>{
  login();const store=useAssistantStore();let resolve,calls=0,received
  http.post=async(_url,body,config)=>{calls++;received={body,config};return await new Promise(r=>{resolve=r})}
  await store.refreshStatus()
  const pending=store.ask('comparison','问题','旧对比','old-key',()=> 'no',payload())
  assert.equal(store.busy,true);assert.equal(store.sessions.comparison[0].state,'pending')
  assert.equal(await store.ask('comparison','重复','新对比','new-key',()=> 'no',payload()),false)
  assert.equal(calls,1);assert.equal(received.config.headers.Authorization,'Bearer test-jwt');assert.equal(received.config.timeout,90000)
  resolve({data:{success:true,data:reply}});await pending
  assert.equal(store.sessions.comparison[0].state,'done');assert.equal(store.sessions.comparison[0].contextKey,'old-key')
  assert.equal(store.sessions.comparison[0].reply.inputTokens,100);assert.equal(store.busy,false)
})
test('failed calls remain errors without silently substituting rules',async()=>{
  login();const store=useAssistantStore();http.post=async()=>{throw {status:503,message:'DeepSeek API 余额不足'}}
  await store.ask('comparison','q','c','k',()=>{throw new Error('do not fake a response')},payload())
  assert.equal(store.sessions.comparison[0].mode,'ai');assert.equal(store.sessions.comparison[0].state,'error')
  assert.match(store.sessions.comparison[0].answer,/余额不足/);assert.equal(store.busy,false)
})
test('an account switch discards late replies and the new account never sees the old response',async()=>{
  login();const store=useAssistantStore();await store.refreshStatus();let resolve
  http.post=async()=> await new Promise(r=>{resolve=r})
  const pending=store.ask('comparison','旧账号问题','c','k',()=> 'no',payload())
  login(456);assert.equal(store.sessions.comparison.length,0)
  resolve({data:{success:true,data:reply}});await pending
  assert.equal(store.sessions.comparison.length,0);assert.equal(store.busy,false)
})
test('only current successful turns are sent, and visible optional scores remain optional',()=>{
  const history=[{question:'旧对象',answer:'old',contextKey:'old'},{question:'TEST-2',answer:'a'.repeat(3000),contextKey:'now'},{question:'failed',answer:'err',contextKey:'now',state:'error'},{question:'pending',answer:'',contextKey:'now',state:'pending'}]
  const turns=currentHistory(history,'now');assert.equal(turns.length,1);assert.equal(turns[0].answer.length,2000)
  const f=blankForm();f.english='通过四级';f.cet4Score='';f.cet6Score='600';f.targetScores=['70','70','110','120'];f.examSubjects[3]='408';f.customSubject='stale hidden subject'
  const study=studyContext(f);assert.equal(study.cet4Score,'');assert.equal(study.cet6Score,'');assert.equal(study.customSubject,'')
  assert.deepEqual(study.scores,['','','','']);assert.deepEqual(study.targetScores,['70','70','110','120']);assert.equal('email' in study,false)
})
test('a named or repeatedly referenced professional record is retrieved even outside the first four candidates',()=>{
  const entries=Array.from({length:8},(_,i)=>({major:{id:`TEST-${i+1}`},school:{name:`测试学校${i+1}`},college:{name:'学院'},ref:{campus:'校区',dataYear:2026,planYear:2027}}))
  assert.equal(candidateEvidence(entries,'TEST-8 为什么入选',[],'k')[0].major.id,'TEST-8')
  const history=[{question:'TEST-8 为什么入选',answer:'此前条目解读',contextKey:'k'},{question:'它有什么风险',answer:'请核对招生要求',contextKey:'k'}]
  assert.equal(candidateEvidence(entries,'它的科目呢',history,'k')[0].major.id,'TEST-8')
  assert.equal(candidateEvidence(entries,'它的科目呢',history,'new')[0].major.id,'TEST-1')
  assert.equal(candidateEvidence(entries,'总体有什么依据',[],'k').length,4)
  assert.deepEqual(evidenceRef(entries[7]),{recordId:'TEST-8',school:'测试学校8',college:'学院',campus:'校区',dataYear:2026,planYear:2027})
  const form=blankForm();form.examYear='2028'
  const continued=selectionPayload(form,4,entries,'它的科目呢',history)
  assert.equal(continued.records[0].recordId,'TEST-8')
  assert.equal(continued.targetYear,2028)
  const changed=selectionPayload(form,4,entries.slice(0,2),'它的科目呢',history)
  assert.deepEqual(changed.records.map(r=>r.recordId),['TEST-1','TEST-2'])
  assert.equal(changed.records.some(r=>r.recordId==='TEST-8'),false)
})
test('continuous selection history stays bounded and excludes failed, pending and blank replies',()=>{
  const completed=Array.from({length:9},(_,i)=>({question:`q${i}`,answer:`a${i}`,contextKey:`step${i}`,context:`第${i}步`,state:'done'}))
  const history=[...completed,{question:'bad',answer:'error',state:'error'},{question:'wait',answer:'',state:'pending'},{question:'blank',answer:' ',state:'done'}]
  const turns=currentHistory(history)
  assert.equal(turns.length,6)
  assert.equal(turns[0].question,'q3')
  assert.equal(turns.at(-1).question,'q8')
})
