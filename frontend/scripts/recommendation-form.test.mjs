import { after, test } from 'node:test'
import assert from 'node:assert/strict'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'
const server = await createServer({ configFile: false, root: fileURLToPath(new URL('../', import.meta.url)), server: { middlewareMode: true, hmr: false }, optimizeDeps: { noDiscovery: true } })
const { blankForm, normalizeForm, scoreTotal, validateStep, targetTotal, preparedSubjectSummary } = await server.ssrLoadModule('/src/features/recommendation/form.ts')
after(() => server.close())
test('missing and partial mock scores remain unknown; a recorded zero is valid', () => {
  const form = blankForm()
  assert.equal(scoreTotal(form), null)
  form.scores = ['60', '65', '', '110']
  assert.equal(scoreTotal(form), null)
  form.scores[2] = '0'
  assert.equal(scoreTotal(form), 235)
  form.scores[0] = '101'
  assert.equal(scoreTotal(form), null)
  assert.match(validateStep(form, 3, 2026), /政治/)
})
test('three subject totals use the 300 point comprehensive paper and ignore unused mathematics', () => {
  const form = blankForm()
  form.scoreFormat = 'three'; form.scores = ['60', '70', '150', '240']
  assert.equal(scoreTotal(form), 370)
  assert.equal(validateStep(form, 3, 2026), '')
  form.scores[3] = '301'
  assert.equal(scoreTotal(form), null)
  assert.match(validateStep(form, 3, 2026), /专业综合/)
})
test('empty scores allow review but incomplete background and goals cannot advance', () => {
  const form = blankForm()
  assert.notEqual(validateStep(form, 1, 2026), '')
  Object.assign(form, { school: ['测试院校'], major: '计算机科学与技术', educationType: '普通本科', degree: '本科', graduation: '2028' })
  assert.equal(validateStep(form, 1, 2026), '')
  assert.notEqual(validateStep(form, 2, 2026), '')
  Object.assign(form, { examYear: '2028', applyType: '专硕', studyMode: '全日制', targetMajor: ['计算机技术'], targetRegion: ['北京'], tiers: ['211'], examPreference: '优先408' })
  assert.equal(validateStep(form, 2, 2026), '')
  assert.equal(validateStep(form, 3, 2026), '')
  form.examYear = '2025'
  assert.notEqual(validateStep(form, 2, 2026), '')
})
test('malformed browser drafts cannot introduce null arrays, extra fields or invalid hour ranges', () => {
  const form = normalizeForm({ school: ['测试院校', '其他院校'], targetMajor: [null, ' 计算机技术 ', '计算机技术', 42], scores: null, progress: ['强化阶段'], hours: 100, scoreFormat: 'bad', fabricatedProbability: '95%' })
  assert.deepEqual(form.school, ['测试院校'])
  assert.deepEqual(form.targetMajor, ['计算机技术'])
  assert.deepEqual(form.scores, ['', '', '', ''])
  assert.equal(form.progress.length, 4)
  assert.equal(form.hours, 12)
  assert.equal(form.scoreFormat, 'four')
  assert.equal('fabricatedProbability' in form, false)
})

test('CET scores are optional for both levels; supplied scores must be valid', () => {
  const form = blankForm()
  Object.assign(form, { school: ['测试院校'], major: '计算机科学与技术', educationType: '普通本科', degree: '本科', graduation: '2028', english: '通过四级' })
  assert.equal(validateStep(form, 1, 2026), '')
  form.cet4Score = '520'
  assert.equal(validateStep(form, 1, 2026), '')
  form.cet4Score = '711'
  assert.match(validateStep(form, 1, 2026), /0–710/)
  form.english = '通过六级'; form.cet4Score = ''
  assert.equal(validateStep(form, 1, 2026), '')
  form.cet6Score = '530'
  assert.equal(validateStep(form, 1, 2026), '')
  form.cet4Score = '520.5'
  assert.match(validateStep(form, 1, 2026), /整数/)
  form.english = '未通过'
  assert.equal(validateStep(form, 1, 2026), '')
})
test('CET scores survive draft restoration and older drafts keep the new fields empty', () => {
  const restored = normalizeForm({ english: '通过六级', cet4Score: '520', cet6Score: '530' })
  assert.equal(restored.cet4Score, '520')
  assert.equal(restored.cet6Score, '530')
  assert.equal(normalizeForm({ english: '通过四级' }).cet4Score, '')
})

test('education type is optional and target scores remain separate from mock scores', async () => {
  const { targetTotal } = await server.ssrLoadModule('/src/features/recommendation/form.ts')
  const form = blankForm()
  Object.assign(form, { school: ['测试院校'], major: '计算机', degree: '本科', graduation: '2028', targetScores: ['70','70','110','120'] })
  assert.equal(validateStep(form,1,2026),'')
  assert.equal(targetTotal(form),370)
  assert.equal(scoreTotal(form),null)
  form.targetScores[0]='101'
  assert.match(validateStep(form,3,2026),/目标分数/)
  assert.equal(normalizeForm({ targetScores:null,examSubjects:null }).targetScores.length,4)
})

test('numeric input drafts normalize to string scores and keep the target total usable', () => {
  const form = normalizeForm({ targetScores:[70,70,110,120], scores:[60,60,100,110] })
  assert.deepEqual(form.targetScores,['70','70','110','120'])
  assert.equal(targetTotal(form),370)
  assert.equal(scoreTotal(form),330)
})

test('prepared subject details survive drafts and remain independent of exam preference and politics scores', () => {
  const form = normalizeForm({ examSubjects:['政治','英语二','数学二','自命题'], customSubject:'测试专业课 999', examPreference:'优先408', targetScores:['70','70','110','120'] })
  assert.equal(preparedSubjectSummary(form),'英语：英语二；数学：数学二；专业课：自命题（测试专业课 999）')
  assert.equal(form.examPreference,'优先408')
  assert.equal(targetTotal(form),370)
  form.examSubjects[3]='408'
  assert.doesNotMatch(preparedSubjectSummary(form),/999/)
  form.examSubjects[1]='其他';form.otherEnglishSubject='测试外语科目'
  assert.match(preparedSubjectSummary(normalizeForm(form)),/其他（测试外语科目）/)
  const legacy=normalizeForm({examSubjects:['政治','英语一','数学一','808 测试专业课']})
  assert.equal(legacy.examSubjects[3],'808 测试专业课')
})
