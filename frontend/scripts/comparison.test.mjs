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
const { workspaceMinDataYear } = await server.ssrLoadModule('/src/api/modules/workspace.ts')
workspaceMinDataYear.value=2026
const { toEntry, refKey, readRefs, resolveEntry, chartScore, comparisonRows, rowValue, fieldNotes, warningsFor, answerQuestion } = await server.ssrLoadModule('/src/features/comparison/data.ts')
const { auth } = await server.ssrLoadModule('/src/stores/auth.ts')
const { useComparisonStore } = await server.ssrLoadModule('/src/stores/comparison.ts')
const { blankForm, targetTotal } = await server.ssrLoadModule('/src/features/recommendation/form.ts')
const { createPlan, selectionAnswer } = await server.ssrLoadModule('/src/features/recommendation/plan.ts')
const { useAssistantStore } = await server.ssrLoadModule('/src/stores/assistant.ts')
const { useSelectionSchemesStore } = await server.ssrLoadModule('/src/stores/selectionSchemes.ts')
after(() => server.close())
beforeEach(() => { localStorage.clear(); sessionStorage.clear(); auth.user = null; auth.token = ''; setActivePinia(createPinia()) })
const field = (raw, extra = {}) => ({ raw, shared: null, ...extra })
function example(id = 'TEST-1', campus = '测试校区') {
  const major = { id, name: '测试专业方向', code: 'TEST', publicSubject: '11', subject: '408', fields: { '25复试线': field('310'), '26复试线': field('350'), '26拟录取均分': field('380'), '26复试人数': field('14'), '26录取人数': field('9'), '26复录比': field('1.3'), '27拟招生人数': field('30') } }
  const college = { name: '测试学院', campus, majors: [major] }
  const school = { name: '测试学校', province: '测试地区', is985: false, colleges: [college] }
  return toEntry(school, college, major)
}
test('identity preserves campus, professional record and separate plan/admission years', () => {
  const e = example()
  assert.equal(e.ref.dataYear, 2026); assert.equal(e.ref.planYear, 2027)
  assert.notEqual(refKey(e.ref), refKey(example('TEST-1', '另一校区').ref))
  assert.notEqual(refKey(e.ref), refKey(example('TEST-2').ref))
  assert.equal(resolveEntry(e.ref, e.school)?.major.id, 'TEST-1')
  assert.equal(resolveEntry({ ...e.ref, campus: '另一校区' }, e.school), null)
  e.major.fields['27复试线'] = field('360')
  assert.equal(resolveEntry(e.ref, e.school), null)
})
test('older data is excluded and unprovided metadata and public codes are never expanded', () => {
  const e = example(); delete e.major.fields['26复试线']; delete e.major.fields['26拟录取均分']; delete e.major.fields['26复试人数']; delete e.major.fields['26录取人数']; delete e.major.fields['26复录比']
  const olderOnly = toEntry(e.school, e.college, e.major)
  assert.equal(olderOnly.ref.dataYear, null)
  assert.equal(rowValue(olderOnly, comparisonRows.find(r => r.key === 'cutoff')), '暂无资料')
  assert.equal(rowValue(e, comparisonRows.find(r => r.key === 'public')), '11')
  assert.equal(rowValue(e, comparisonRows.find(r => r.key === 'degree')), '原资料未单列')
})
test('shared and pending values retain notes and cannot enter the score chart', () => {
  const e = example()
  assert.equal(chartScore(e, '复试线'), 350)
  e.major.fields['26复试线'].shared = '全院共同分数'
  assert.equal(chartScore(e, '复试线'), null)
  assert.ok(fieldNotes(e, '26复试线').some(note => note.includes('共同口径')))
  e.major.fields['26复试线'] = field('350', { status: '口径待核对' })
  assert.equal(chartScore(e, '复试线'), null)
  e.major.fields['26复试线'] = field('350'); e.major.crossFields = [{ fields: ['26复试线'], raw: '350/360', description: '字段归属待核对' }]
  assert.equal(chartScore(e, '复试线'), null)
  // Preserve the recorded ratio even when it differs from a quotient of the counts.
  assert.equal(rowValue(e, comparisonRows.find(r => r.key === 'ratio')), '1.3')
  e.major.fields['27拟招生人数'].shared = '两个方向共同计划'
  assert.match(answerQuestion('招生计划怎么理解', [e]), /两个方向共同计划/)
})
test('mismatched years, subject scopes and zero plans create explicit warnings', () => {
  const a = example('TEST-1'); const b = example('TEST-2')
  b.major.fields['27复试线'] = field('370'); b.major.publicSubject = '22'; b.major.fields['27拟招生人数'] = field('0'); b.major.fields['备注'] = field('27取消招生')
  const changed = toEntry(b.school, b.college, b.major)
  const warnings = warningsFor([a, changed]).join('\n')
  assert.match(warnings, /年份不同/); assert.match(warnings, /考试科目组合/); assert.match(warnings, /原文为 0/); assert.match(warnings, /27取消招生/)
  assert.match(answerQuestion('请预测录取概率和趋势', [a, changed]), /不足/)
})
test('saved references reject malformed objects, deduplicate and cap at four entries', () => {
  const refs = Array.from({ length: 6 }, (_, i) => example(`TEST-${i}`).ref)
  assert.equal(readRefs([null, { ...refs[0], dataYear: '2026' }, refs[0], refs[0], ...refs.slice(1)]).length, 4)
  assert.equal(readRefs([{ ...refs[0], campus: null }]).length, 0)
})
test('comparison store enforces four distinct entries and restores saved schemes', () => {
  const store = useComparisonStore()
  const refs = Array.from({ length: 5 }, (_, i) => example(`TEST-${i}`).ref)
  for (const ref of refs.slice(0, 4)) assert.equal(store.add(ref), '')
  assert.match(store.add(refs[0]), /已在对比/)
  assert.match(store.add(refs[4]), /最多/)
  assert.equal(store.selected.length, 4)
  assert.equal(store.save('测试方案'), true)
  const scheme = store.schemes[0]
  store.remove(refs[0]); assert.equal(store.selected.length, 3)
  store.restore(scheme); assert.equal(store.selected.length, 4)
  store.deleteScheme(scheme.id); assert.equal(store.schemes.length, 0)
  assert.equal(store.selected.length, 4)
})
test('comparison state is isolated by account and failed persistence is not reported as saved', () => {
  const store = useComparisonStore(); store.add(example().ref); store.save('访客方案')
  auth.user = { id: 901, username: 'test-a', roles: ['USER'] }
  assert.equal(store.selected.length, 0); assert.equal(store.schemes.length, 0)
  store.add(example('TEST-A').ref); store.save('账号方案')
  auth.user = null
  assert.equal(store.selected[0].majorId, 'TEST-1'); assert.equal(store.schemes[0].title, '访客方案')
  localStorage.fail = true
  assert.equal(store.save('未持久化方案'), false)
  assert.match(store.storageNotice, /无法保存/)
})

function selectionForm() {
  return Object.assign(blankForm(), { school:['测试本科院校'],major:'计算机',degree:'本科',graduation:'2028',examYear:'2028',applyType:'学硕',studyMode:'全日制',targetMajor:['测试专业方向'],targetRegion:['测试地区'],tiers:['双非'],examPreference:'只接受408' })
}
test('selection filters exact records without inventing history or admission tiers', () => {
  const a=example('TEST-A'); const b=example('TEST-B','另一校区')
  const school={...a.school,colleges:[a.college,b.college]}
  const plan=createPlan([school],selectionForm())
  assert.equal(plan.candidates.length,2); assert.equal(plan.schoolCount,1)
  assert.notEqual(refKey(plan.candidates[0].entry.ref),refKey(plan.candidates[1].entry.ref))
  assert.ok(plan.candidates.every(c=>c.entry.ref.dataYear===2026&&c.entry.ref.planYear===2027))
  assert.ok(plan.candidates[0].risks.some(r=>r.includes('2028')&&r.includes('各年度资料不能替代目标年份公告')))
  assert.equal('probability' in plan.candidates[0],false); assert.equal('tier' in plan.candidates[0],false)
  const f=selectionForm();f.targetRegion=['其他地区'];assert.ok(createPlan([school],f).candidates.every(c=>!c.preference.primary))
  f.targetRegion=['测试地区'];f.targetSchool=['另一个学校'];assert.equal(createPlan([school],f).candidates.length,2)
  f.targetSchool=[];a.major.subjectPending=true;assert.equal(createPlan([school],f).candidates.length,1)
  b.major.fields['27拟招生人数'].raw='0';assert.equal(createPlan([school],f).candidates.length,0)
})
test('selection explains shared plans, separates target and mock, and resolves follow-ups', () => {
  const a=example('TEST-A');a.major.fields['27拟招生人数'].shared='两个方向共同计划'
  const f=selectionForm();f.targetScores=['70','70','110','120']
  const plan=createPlan([a.school],f)
  assert.equal(targetTotal(f),370)
  assert.match(selectionAnswer('目标分和模考分',f,4,plan),/目标总分：370；模考总分：未完整填写/)
  assert.match(selectionAnswer('TEST-A 为什么入选',f,4,plan),/两个方向共同计划/)
  const history=[{question:'TEST-A 为什么入选',contextKey:`4|${plan.id}`}]
  assert.match(selectionAnswer('这条有什么风险',f,4,plan,history),/TEST-A/)
  assert.match(selectionAnswer('请算录取概率和趋势',f,4,plan),/不能.*换算.*录取概率/)
  assert.match(selectionAnswer('四六级分数必须填吗',f,3,null),/都选填/)
})
test('assistant entry points share history, retain context revisions and isolate accounts', () => {
  const store=useAssistantStore()
  store.ask('comparison','侧栏提问','A校','a',(q,h)=>`回答 ${q}，前文 ${h.length}`)
  store.ask('comparison','悬浮追问','A校','a',(q,h)=>`回答 ${q}，前文 ${h.length}`)
  assert.equal(store.sessions.comparison.length,2);assert.match(store.sessions.comparison[1].answer,/前文 1/)
  store.ask('comparison','更换院校后提问','B校','b',()=> '基于新院校')
  assert.equal(store.sessions.comparison[0].contextKey,'a');assert.equal(store.sessions.comparison[2].contextKey,'b')
  assert.equal(store.sessions.selection.length,0)
  auth.user={id:902,username:'test-b',roles:['USER']};assert.equal(store.sessions.comparison.length,0)
  auth.user=null;assert.equal(store.sessions.comparison.length,3)
  store.clear('comparison');assert.equal(store.sessions.comparison.length,0)
})

test('saved selection conditions can be restored without retaining stale source data', () => {
  const store=useSelectionSchemesStore();const a=example('TEST-A');const plan=createPlan([a.school],selectionForm())
  assert.equal(store.save(plan),true);assert.equal(store.schemes.length,1)
  assert.equal(store.schemes[0].form.examYear,'2028')
  assert.equal('candidates' in store.schemes[0],false)
  auth.user={id:904,username:'test-save',roles:['USER']};assert.equal(store.schemes.length,0)
  auth.user=null;assert.equal(store.schemes.length,1)
  store.remove(plan.id);assert.equal(store.schemes.length,0)
  localStorage.fail=true;assert.equal(store.save(plan),false);assert.equal(store.schemes.length,0)
})

test('repeated follow-ups retain a specific major when one school has multiple records', () => {
  const a=example('TEST-A');const b=example('TEST-B','另一校区')
  const plan=createPlan([{...a.school,colleges:[a.college,b.college]}],selectionForm())
  const f=selectionForm();const history=[{question:'TEST-A 为什么入选',contextKey:`4|${plan.id}`},{question:'这条有什么风险',contextKey:`4|${plan.id}`}]
  const answer=selectionAnswer('它还有哪些风险',f,4,plan,history)
  assert.match(answer,/TEST-A/);assert.doesNotMatch(answer,/TEST-B/)
})

test('comparison years follow backend policy changes without a frontend threshold',()=>{
  const e=example()
  workspaceMinDataYear.value=2027
  const next=toEntry(e.school,e.college,e.major)
  assert.equal(next.ref.dataYear,null);assert.equal(next.ref.planYear,2027)
  workspaceMinDataYear.value=2025
  delete e.major.fields['26复试线'];delete e.major.fields['26复试人数'];delete e.major.fields['26录取人数'];delete e.major.fields['26拟录取均分']
  assert.equal(toEntry(e.school,e.college,e.major).ref.dataYear,2025)
  workspaceMinDataYear.value=2026
})
