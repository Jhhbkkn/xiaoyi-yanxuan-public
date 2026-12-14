import { after, test } from 'node:test'
import assert from 'node:assert/strict'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'

const server = await createServer({ configFile: false, root: fileURLToPath(new URL('../', import.meta.url)),
  server: { middlewareMode: true, hmr: false }, optimizeDeps: { noDiscovery: true } })
const { totalScore, subjectScores, admissionRate, annualAdmissionSummary } = await server.ssrLoadModule('/src/utils/admissionMetrics.ts')
after(() => server.close())
const field = (raw, detail = {}, extra = {}) => ({ raw, shared: null, detail, ...extra })

test('only-total scores and annotated totals use the recorded total', () => {
  assert.equal(totalScore(field('293（未公布单科分数）', { 总分数值: 293 })), 293)
  assert.equal(totalScore(field('293')), 293)
  assert.equal(totalScore(field('60/61/80/90/295')), 295)
  assert.equal(totalScore(field('60/61/80/90')), null)
  assert.equal(totalScore(field('0', {}, { status: '截图均分为0待核对' })), null)
  assert.equal(totalScore(field('999', { 总分数值: 999 })), null)
})

test('three-subject medical scores retain 211 without a math bar or placeholder subject', () => {
  const medical = field('53/61/211/0/325', { 单科及总分: { 政治: 53, 英语: 61, 临床医学综合能力: 211, 原表第四列占位: 0, 总分: 325 } })
  assert.deepEqual(subjectScores(medical), [
    { name: '政治', max: 100, value: 53 }, { name: '英语', max: 100, value: 61 },
    { name: '临床医学综合能力', max: 300, value: 211 },
  ])
  assert.equal(totalScore(medical), 325)
  assert.ok(subjectScores({ ...medical, status: '待核对' }).every(item => item.value === null))
  assert.equal(totalScore({ ...medical, status: '待核对' }), null)
})

test('shared, transfer and pending counts do not produce an individual admission rate', () => {
  assert.equal(admissionRate(field('201', {}, { shared: '全校复试人数' }), field('52')), null)
  assert.equal(admissionRate(field('7'), field('7+12（调剂）')), null)
  assert.equal(admissionRate(field('8', {}, { status: '待核对' }), field('6')), null)
  assert.equal(admissionRate(field('0'), field('0')), null)
  assert.equal(admissionRate(field('10'), field('8')), 80)
})


test('totals preserve annotations and shared scopes without guessing count or population', () => {
  assert.deepEqual(annualAdmissionSummary({ actualAdmittedRaw: '5+24（调剂）', admittedRaw: '5' }),
    { total: '29', breakdown: '5+24（调剂）', firstChoice: '5', transfer: '24', scope: '一志愿' })
  for (const raw of ['5+24专项', '29（含调剂）', '5+24调剂+1', '全院29']) {
    assert.deepEqual(annualAdmissionSummary({ actualAdmittedRaw: raw, admittedRaw: '5' }),
      { total: raw, breakdown: null, firstChoice: null, transfer: null, scope: '录取表' })
  }
  assert.deepEqual(annualAdmissionSummary({ actualAdmittedRaw: '5+24调剂', admittedRaw: '5', sharedFieldRefs: { actualAdmittedRaw: '全院' } }),
    { total: '5+24调剂', breakdown: null, firstChoice: null, transfer: null, scope: '录取表' })
  assert.equal(annualAdmissionSummary({ actualAdmittedRaw: '5+24调剂', admittedRaw: '24', population: '调剂' }).scope, '调剂')
  assert.equal(annualAdmissionSummary({ admittedRaw: '5' }).total, null)
})

test('persisted admission breakdown is authoritative and does not reparse missing stored counts', () => {
  const row={actualAdmittedRaw:'5+24调剂',admittedRaw:'5',structuredProvenance:{formatVersion:1,kind:'SNAPSHOT'},admissionBreakdown:{totalRaw:'29',firstChoiceRaw:'5',transferRaw:'24',scope:'一志愿'}}
  assert.deepEqual(annualAdmissionSummary(row),{total:'29',breakdown:'5+24调剂',firstChoice:'5',transfer:'24',scope:'一志愿'})
  assert.deepEqual(annualAdmissionSummary({...row,admissionBreakdown:{scope:'范围待确认'}}),{total:null,breakdown:null,firstChoice:null,transfer:null,scope:'范围待确认'})
})
