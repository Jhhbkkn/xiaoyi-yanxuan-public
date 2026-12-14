import { after, test } from 'node:test'
import assert from 'node:assert/strict'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'
const server = await createServer({ configFile: false, root: fileURLToPath(new URL('../', import.meta.url)),
  resolve: { alias: { '@': fileURLToPath(new URL('../src', import.meta.url)) } },
  server: { middlewareMode: true, hmr: false }, optimizeDeps: { noDiscovery: true } })
after(() => server.close())
const { withAnnualSnapshotRows } = await server.ssrLoadModule('/src/utils/annualSnapshotRows.ts')
const field = (raw, extra = {}) => ({ raw, shared: null, ...extra })
const major = (fields) => ({ id: 'A', name: '计算机技术', code: '085404', fields, subject: '832', subjectName: '数据结构' })
const annual = (extra = {}) => ({ recordId:'A', year:2026, direction:'', notes:[], source:{title:'手册'}, ...extra })

test('missing recent years use same-major same-year snapshot fields and preserve zero', () => {
  const rows = withAnnualSnapshotRows([], major({ '26复试线':field('264'), '26拟录取均分':field('293'), '26录取人数':field('0'), '25复试线':field('260'), '27拟招生人数':field('20') }), '学院')
  assert.deepEqual(rows.map(r => r.year), [2026,2025])
  assert.equal(rows[0].cutoff,264)
  assert.equal(rows[0].admittedRaw,'0')
  assert.equal(rows[1].cutoff,260)
  assert.ok(rows[0].snapshotFields.length)
})
test('existing handbook values win and compatible missing fields can be filled', () => {
  const original = annual({cutoff:264, admittedRaw:'5'})
  const rows = withAnnualSnapshotRows([original], major({'26复试线':field('300'),'26录取人数':field('5'),'26拟录取均分':field('293.4')}), '学院')
  assert.equal(rows.length,1)
  assert.equal(rows[0].cutoff,264)
  assert.equal(rows[0].admittedMean,293.4)
  assert.equal(original.admittedMean,undefined)
})
test('conflicting totals do not contaminate first-choice scores and scoped directions stay isolated', () => {
  const m=major({'26录取人数':field('5+24调剂'),'26拟录取均分':field('299')})
  const rows=withAnnualSnapshotRows([annual({admittedRaw:'5',admittedMean:293.4})],m,'学院')
  assert.equal(rows[0].admittedRaw,'5')
  assert.equal(rows[0].admittedMean,293.4)
  assert.equal(withAnnualSnapshotRows([annual({direction:'01'})],m,'学院')[0].admittedRaw,undefined)
  assert.equal(withAnnualSnapshotRows([annual({population:'专项'})],m,'学院')[0].admittedRaw,undefined)
})
test('shared, pending and cross-column data remain traceable without invented numeric values', () => {
  const m=major({'26复试线':field('300',{status:'待核对'}),'26录取人数':field('50',{shared:'全院'}),'25均分':field('310')})
  m.crossFields=[{fields:['25均分'],raw:'310'}]
  const rows=withAnnualSnapshotRows([],m,'学院')
  assert.equal(rows[0].cutoff,null)
  assert.equal(rows[0].admittedRaw,null)
  assert.equal(rows[1].admittedMean,null)
  assert.equal(rows[0].snapshotFields.length,2)
})
test('legacy transfer counts enter the unified total without replacing admission statistics', () => {
  const [row]=withAnnualSnapshotRows([],major({'26录取人数':field('5+24（调剂）')}),'学院')
  assert.equal(row.actualAdmittedRaw,'5+24（调剂）')
  assert.equal(row.admittedRaw,'5+24（调剂）')
})
