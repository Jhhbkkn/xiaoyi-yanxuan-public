import { after, test } from 'node:test'
import assert from 'node:assert/strict'
import { fileURLToPath } from 'node:url'
import { createServer as httpServer } from 'node:http'
import { createServer } from 'vite'
globalThis.localStorage={getItem(){return null},setItem(){},removeItem(){}}
globalThis.sessionStorage=globalThis.localStorage
const root=fileURLToPath(new URL('../',import.meta.url))
const server=await createServer({configFile:false,root,resolve:{alias:{'@':`${root}/src`}},server:{middlewareMode:true,hmr:{server:httpServer()}},optimizeDeps:{noDiscovery:true,include:[]}})
const {loadPlanEvidence,yearRange}=await server.ssrLoadModule('/src/features/recommendation/evidence.ts')
const {createPlan,selectionAnswer,sortCandidates,englishAssessment}=await server.ssrLoadModule('/src/features/recommendation/plan.ts')
const {buildShortlist}=await server.ssrLoadModule('/src/features/recommendation/shortlist.ts')
const {blankForm}=await server.ssrLoadModule('/src/features/recommendation/form.ts')
const {workspaceMinDataYear}=await server.ssrLoadModule('/src/api/modules/workspace.ts')
after(()=>server.close())
const candidate=i=>({entry:{major:{id:`TEST-${i}`},school:{name:'测试学校'},college:{name:'学院'},ref:{campus:'校区'}},reasons:[],risks:[]})
function evidence(id) {return {identity:{recordId:id,school:'测试学校',college:'学院',campus:'校区'},history:{recordedAdmissionYears:[2024,2026],recordedPlanYears:[2027],missingAdmissionYears:[2025],missingFieldsByYear:{2024:['录取人数'],2025:['复试线']},recordedFields:{'24复试线':{raw:'300'},'26复试线':{raw:'350'}},supplement:{annual:[],rules:[],finance:[]}}}}
test('year labels represent actual years and do not conceal gaps',()=>{
 assert.equal(yearRange([2026,2024,2025,2024]),'2024—2026')
 assert.equal(yearRange([2024,2026]),'2024、2026')
 assert.equal(yearRange([2025]),'2025');assert.equal(yearRange([]),'未收录')
})
test('every candidate gets an assessment summary in bounded batches and gaps survive rule followups',async()=>{
 const plan={id:'plan',candidates:Array.from({length:103},(_,i)=>candidate(i)),schoolCount:1}
 const calls=[]
 const assessment={band:'冲刺参考',reason:'三年达到两年',years:[{year:2026,cutoff:350,admissionScore:365,admissionMetric:'录取初试均分',admissionDifference:-23,scopeNote:null,subjectShortfalls:[],passes:false}],checks:[]}
 await loadPlanEvidence(plan,async ids=>{calls.push(ids);return {entries:ids.map(evidence),assessments:Object.fromEntries(ids.map(id=>[id,assessment])),schoolMaterials:{测试学校:{scopeNotice:'学校范围原文'}}}})
 assert.deepEqual(calls.map(c=>c.length),[50,50,3])
 assert.ok(plan.candidates.every(c=>c.coverage && c.assessment && !c.evidence))
 assert.match(plan.candidates[42].risks.join(''),/缺失录取年度：2025/)
 const answer=selectionAnswer('TEST-42 的历年资料范围？',blankForm(),4,plan)
 assert.match(answer,/2024、2026/);assert.match(answer,/2025/);assert.doesNotMatch(answer,/近一年/)
 const followup=selectionAnswer('TEST-42 的分层依据和逐年过线情况是什么？',blankForm(),4,plan)
 assert.match(followup,/冲刺参考/);assert.match(followup,/录取分差 -23/)
 assert.match(selectionAnswer('这份方案怎么划分冲稳保？',blankForm(),4,plan),/冲刺参考 1 所/)
})
test('ranked shortlists cap each tier and show a school only once per tier',()=>{
 const make=(band,index)=>({entry:{school:{name:`${band}学校${index}`}},assessment:{band,years:[]}})
 const groups=['冲刺参考','稳妥参考','保底参考','待评估'].flatMap(band=>Array.from({length:15},(_,i)=>make(band,i)))
 const list=buildShortlist([groups[0],...groups,groups[1]])
 assert.deepEqual(['冲刺参考','稳妥参考','保底参考','待评估'].map(band=>list[band].length),[8,8,8,5])
 assert.equal(list.综合候选.length,10)
 assert.equal(new Set(list.冲刺参考.map(c=>c.entry.school.name)).size,8)
 assert.equal(list.综合候选.some(c=>c.assessment.band==='待评估'),false)
})
test('a fully pending plan shows up to five schools with useful years and leaves tiers empty',()=>{
 const rows=Array.from({length:30},(_,i)=>({entry:{school:{name:`学校${i}`}},assessment:{band:'待评估',years:Array.from({length:i%3},()=>({canConfirm:true}))},preference:{primary:true}}))
 const list=buildShortlist(rows)
 assert.equal(list.综合候选.length,5)
 assert.equal(list.综合候选[0].assessment.years.length,2)
 assert.deepEqual(['冲刺参考','稳妥参考','保底参考'].map(key=>list[key].length),[0,0,0])
})
test('nationwide candidates retain alternatives and use preferences and comparable mock results to order them',()=>{
 const form={...blankForm(),targetRegion:['上海'],targetMajor:['计算机'],tiers:['985'],targetSchool:['关注大学'],examYear:'2028',studyMode:'全日制'}
 const school=(name,id,province,is985,majorName='计算机技术')=>({name,province,is985,colleges:[{name:'学院',majors:[{id,name:majorName,fields:{}}]}]})
 const plan=createPlan([school('外地大学','OUT','福建',false),school('关注大学','NAMED','江苏',false),school('上海甲大学','LOCAL-1','上海',true),school('上海乙大学','LOCAL-2','上海',true),school('无匹配大学','NONE','上海',true,'教育学'),school('非全日制大学','PART','上海',true,'计算机技术（非全日制）')],form)
 assert.equal(plan.searchedSchoolCount,6)
 assert.equal(plan.schoolCount,4)
 assert.equal(plan.candidates[0].entry.major.id,'NAMED')
 assert.equal(plan.candidates.at(-1).entry.major.id,'OUT')
 assert.equal(plan.candidates.at(-1).preference.primary,false)
 plan.candidates.find(c=>c.entry.major.id==='LOCAL-2').assessment={band:'稳妥参考',comparableYears:3}
 sortCandidates(plan)
 assert.equal(plan.candidates[1].entry.major.id,'LOCAL-2')
})
test('English assessment uses active CET scores and the separate mock-to-target gap',()=>{
 const form={...blankForm(),english:'通过四级',cet4Score:'510',cet6Score:'650',scores:['','60','',''],targetScores:['','72','','']}
 const text=englishAssessment(form)
 assert.match(text,/四级 510 分/); assert.match(text,/还有 12 分/); assert.doesNotMatch(text,/650/)
})
test('failed or mismatched evidence never silently produces a latest-year-only plan',async()=>{
 const plan={candidates:[candidate(1)]}
 await assert.rejects(loadPlanEvidence(plan,async()=>{throw new Error('network')}),/network/)
 await assert.rejects(loadPlanEvidence(plan,async()=>({entries:[{...evidence('TEST-1'),identity:{...evidence('TEST-1').identity,college:'其他学院'}}]})),/读取失败/)
})
test('a historical-only major is retained instead of disappearing behind a year threshold',()=>{
 workspaceMinDataYear.value=2000
 const form={...blankForm(),targetRegion:['北京'],targetMajor:['计算机'],tiers:['双非'],examYear:'2028'}
 const school={name:'测试学校',province:'北京',is985:false,is211:false,colleges:[{name:'学院',majors:[{id:'OLD-1',name:'计算机技术',fields:{'24复试线':{raw:'300'}}},{id:'SUP-1',name:'计算机技术',fields:{}}]}]}
 const plan=createPlan([school],form)
 assert.equal(plan.candidates.length,2)
 assert.equal(plan.candidates[0].entry.ref.dataYear,2024)
})
