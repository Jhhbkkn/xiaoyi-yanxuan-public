import type { PreviewSchool } from '@/api/preview'
import { chartScore, fieldFor, fieldNotes, refKey, schoolLevels, schoolRegion, toEntry, warningsFor, type ComparisonEntry } from '@/features/comparison/data'
import { displayField } from '@/utils/admissionMetrics'
import { scoreRows, scoreTotal, targetTotal, preparedSubjectSummary, type SelectionForm } from './form'
import type { AssistantMessage } from '@/stores/assistant'
import type { SourceEvidence, SchoolMaterials, SelectionAssessment, AdmissionCoverage } from '@/api/modules/sourceEvidence'
import { yearRange } from './evidence'
import { mentionsRecord } from '@/features/assistant/context'
import { buildShortlist, shortlistBands } from './shortlist'

export interface SelectionCandidate {
  entry: ComparisonEntry; reasons: string[]; risks: string[]; evidence?: SourceEvidence; schoolMaterials?: SchoolMaterials;
  assessment?: SelectionAssessment; confirmedYears?: number[]; coverage?: AdmissionCoverage; preference?: CandidatePreference
}
export const assessmentQuestion = /冲刺|稳妥|保底|待评估|冲稳保|分层|梯度|过线|录取分差/
interface CandidatePreference { named: boolean; region: boolean; tier: boolean; primary: boolean; subject: boolean }
export interface SelectionPlan {
  id: string; createdAt: string; form: SelectionForm; candidates: SelectionCandidate[]; schoolCount: number; searchedSchoolCount: number
}
const clean = (text: string) => text.replace(/\s/g, '').toLocaleLowerCase()
export function createPlan(schools: PreviewSchool[], form: SelectionForm): SelectionPlan {
  const snapshot = JSON.parse(JSON.stringify(form)) as SelectionForm
  const candidates: SelectionCandidate[] = []
  for (const school of schools) {
    const region = snapshot.targetRegion.some(r => [school.province, school.city].includes(r))
    const tier = snapshot.tiers.some(t => schoolLevels(school).split(' · ').includes(t))
    const named = snapshot.targetSchool.includes(school.name)
    const primary = named || ((!snapshot.targetRegion.length || region) && (!snapshot.tiers.length || tier))

    for (const college of school.colleges) for (const major of college.majors) {
      if (!snapshot.targetMajor.some(m => clean(major.name).includes(clean(m)) || (!!major.code && clean(major.code) === clean(m)))) continue
      if (snapshot.examPreference === '只接受408' && (major.subject !== '408' || major.subjectPending)) continue
      if (snapshot.applyType !== '学硕/专硕' && major.degree && ['学硕', '专硕'].includes(major.degree) && snapshot.applyType !== major.degree) continue
      const explicitMode = /非全日制/.test(major.name) ? '非全日制' : /全日制/.test(major.name) ? '全日制' : ''
      if (snapshot.studyMode && explicitMode && snapshot.studyMode !== explicitMode) continue
      const entry = toEntry(school,college,major)
      const planField = fieldFor(entry,'拟招生人数',true)
      if (planField && String(planField.raw).trim() === '0' && !planField.shared && !fieldNotes(entry,`${String(entry.ref.planYear).slice(-2)}拟招生人数`).length) continue
      if (/取消招生|停止招生|暂停招生|不再招生/.test(String(major.fields['备注']?.raw || ''))) continue
      const reasons = [`专业“${major.name}”符合所选方向。`]
      if (named) reasons.push('这是你填写的目标院校，优先展示。')
      if (snapshot.targetRegion.length) reasons.push(`学校登记地区 ${schoolRegion(school) || '未标注'}${region ? '符合' : '超出'}意向地区。`)
      if (snapshot.tiers.length) reasons.push(`院校层次 ${schoolLevels(school)}${tier ? '符合' : '超出'}层次偏好。`)
      if (major.subject === '408') reasons.push(`资料标注专业课为 408${major.subjectYear ? `（${major.subjectYear} 年）` : ''}，可结合你的科目偏好核对。`)
      const risks = warningsFor([entry])
      risks.push(`你的报考目标为 ${snapshot.examYear} 年；已有各年度资料不能替代目标年份公告，录取人数与招生计划分别核对。`)
      risks.push('意向地区按学校登记地址匹配，实际培养地点请核对学院或校区。')
      risks.push('原资料未完整单列学习方式和报考资格，需进一步核对，不代表已满足报考条件。')
      candidates.push({ entry, reasons, risks, preference: { named, region, tier, primary, subject: major.subject === '408' && !major.subjectPending } })
    }
  }
  const plan = { id: crypto.randomUUID(), createdAt: new Date().toISOString(), form: snapshot, candidates,
    schoolCount: new Set(candidates.map(candidate => candidate.entry.school.name)).size, searchedSchoolCount: schools.length }
  sortCandidates(plan)
  return plan
}

const collator = new Intl.Collator('zh-Hans-CN-u-co-pinyin')
const referenceOrder = { 稳妥参考: 0, 保底参考: 1, 冲刺参考: 2, 待评估: 3 }
export function sortCandidates(plan: SelectionPlan) {
  const scoreOrder = (a: SelectionCandidate, b: SelectionCandidate) => {
    const left = a.assessment, right = b.assessment
    if (!left || !right || left.band !== right.band || left.band === '待评估') return 0
    const verified = (right.verifiedSubjectYears ?? 0) - (left.verifiedSubjectYears ?? 0)
    const margin = (right.cutoffMargin ?? -500) - (left.cutoffMargin ?? -500)
    return verified || margin
  }
  const comparisonOrder = (a: SelectionCandidate, b: SelectionCandidate) =>
    (referenceOrder[a.assessment?.band ?? '待评估'] - referenceOrder[b.assessment?.band ?? '待评估'])
    || ((b.assessment?.comparableYears ?? 0) - (a.assessment?.comparableYears ?? 0))
    || scoreOrder(a,b)
  const prioritizeDifficulty = plan.form.priorities.includes('上岸难度')
  const prioritizeCity = plan.form.priorities.includes('所在城市')
  const prioritizeTier = plan.form.priorities.includes('院校层次')
  plan.candidates.sort((a,b) => {
    const pa = a.preference, pb = b.preference
    const preferred = Number(!!pb?.named) - Number(!!pa?.named) || Number(!!pb?.primary) - Number(!!pa?.primary)
    const city = Number(!!pb?.region) - Number(!!pa?.region)
    const tier = Number(!!pb?.tier) - Number(!!pa?.tier)
    const subject = plan.form.examPreference === '优先408' ? Number(!!pb?.subject) - Number(!!pa?.subject) : 0
    return preferred || subject
      || (prioritizeDifficulty ? comparisonOrder(a,b) : 0)
      || (prioritizeCity ? city : 0) || (prioritizeTier ? tier : 0)
      || (city + tier)
      || comparisonOrder(a,b)
      || collator.compare(a.entry.school.name,b.entry.school.name)
      || collator.compare(a.entry.college.name,b.entry.college.name)
      || refKey(a.entry.ref).localeCompare(refKey(b.entry.ref))
  })
}

export function englishAssessment(form: SelectionForm): string {
  const cet4 = ['通过四级','通过六级'].includes(form.english) && form.cet4Score ? `四级 ${form.cet4Score} 分` : ''
  const cet6 = form.english === '通过六级' && form.cet6Score ? `六级 ${form.cet6Score} 分` : ''
  const background = [form.english, cet4, cet6].filter(Boolean).join('，')
  const rawScore = form.scores[1]?.trim(), rawGoal = form.targetScores[1]?.trim()
  const score = rawScore ? Number(rawScore) : null
  const goal = rawGoal ? Number(rawGoal) : null
  const parts = [background ? `英语背景 ${background}。` : '英语背景尚未填写。']
  if (score !== null && Number.isFinite(score)) {
    parts.push(`本次英语模考 ${score} 分。`)
    if (goal !== null && Number.isFinite(goal) && goal > score) parts.push(`距离英语目标还有 ${Math.round((goal-score)*10)/10} 分，建议按题型检查失分。`)
  } else if (background) {
    parts.push('建议用所选英语科目完成一次限时真题，确定目前的备考水平。')
  }
  parts.push('四六级用于英语背景评估，院校报考要求以适用公告为准。')
  return parts.join('')
}
export function preparationAdvice(form: SelectionForm): string[] {
  const items = scoreRows(form).filter(row=>!form.progress[row.index] || form.progress[row.index] === '基础阶段' || form.progress[row.index] === '未开始').map(row=>`${row.name}：${form.progress[row.index] || '进度未填写'}，建议先梳理考纲与基础知识，再安排练习和阶段测评。`)
  items.unshift(englishAssessment(form))
  if (form.foundation) items.unshift(`当前基础自评为“${form.foundation}”，可用一次完整自测核对薄弱环节；自评不换算为录取概率。`)
  items.push(`按你填写的每日 ${form.hours} 小时安排学习与复盘，优先保证计划能持续执行。`)
  return items
}
export function selectionAnswer(question: string, form: SelectionForm, step: number, plan: SelectionPlan | null, history: AssistantMessage[] = []): string {
  const trimmed = question.trim()
  if (/^(你是谁|你叫什么|介绍一下自己|你好|嗨|哈喽|在吗|在不在)[？?！!~～。]*$/i.test(trimmed)) {
    return '我是小怡呀～陪你一起看计算机考研院校、聊备考的小伙伴，登录后就能直接和我自由聊天啦。'
  }
  if (/概率|几率|能考上|保证/.test(question)) return '已收录的多年资料可供逐年核对，但不能直接换算成录取概率或保证录取。冲刺、稳妥、保底需要进一步核对同口径招生、录取情况和报考条件。'
  if (/四六级|四级|六级|英语水平/.test(question)) return `四六级情况在第一步“基本信息”中填写，用于记录英语背景，四级和六级成绩都选填。选择“通过六级”后可分别记录四级、六级分数；未填分数不会阻止生成候选方案。${form.english ? `你当前填写：${form.english}${form.cet4Score ? `，四级 ${form.cet4Score} 分` : ''}${form.cet6Score ? `，六级 ${form.cet6Score} 分` : ''}。` : '你尚未填写四六级情况。'}是否有硬性报考要求，需要逐校核对公告。`
  if (/目标分|模考|当前成绩|成绩怎么/.test(question)) return `目标分是你的备考目标，模考成绩是当前测评，两者单独记录，不互相补全。当前目标总分：${targetTotal(form) ?? '未完整填写'}；模考总分：${scoreTotal(form) ?? '未完整填写'}。总分只有在适用科目完整填写后计算，也不直接转成匹配度或录取概率。`
  if (/备考|复习|学习时长|学习基础|进度/.test(question)) return preparationAdvice(form).join('\n')
  if (/教育|学历|毕业|本科背景/.test(question)) return `院校与专业用于记录你的教育背景，学历层次与教育类型分别填写。教育类型选填；毕业年份填写预计或实际年份。${form.school.length ? `当前院校：${form.school.join('、')}；专业：${form.major || '未填'}；学历：${form.degree || '未填'}。` : '你尚未填写院校背景。'}不会仅凭本科院校推断是否具备报考资格。`
  if (/当前准备科目|科目偏好|报考偏好|英语一|英语二|数学一|数学二|数学三|408|自命题|考试科目/.test(question)) return `“只接受408”仅保留已标注 408 且非待核对的条目；“优先408”优先展示这些条目；“接受自命题”或“都可以”保留其他科目选择。第三步“当前准备科目”记录实际正在复习的方向，两者可以不同，不会自动改写彼此。具体年份、公共课和专业课必须核对原公告。你当前偏好：${form.examPreference || '未填'}；自己填写的科目：${preparedSubjectSummary(form)}。`
  if (!plan || step !== 4) {
    const hints = ['填写院校、专业、学历层次和毕业年份，教育类型和四六级成绩选填。','设置报考年份、学位类型、学习方式、专业、地区和考试偏好。目标院校、地区和层次用于优先排序，方案仍会检索全国资料。','选择英语、数学和专业课的当前备考方向，记录目标分与模考分、学习基础、复习进度及学习时长。未知信息可以留空。']
    return `当前是第 ${step} 步。${hints[step-1] || hints[0]}你可以继续问我某个填写项目的含义。当前为规则问答，尚不能自由生成复杂择校推理。`
  }
  const recordMatches = plan.candidates.filter(c=>mentionsRecord(question,c.entry.major.id))
  const named = recordMatches.length ? recordMatches : plan.candidates.filter(c=>question.includes(c.entry.school.name))
  // A short follow-up may refer to the last explicitly named professional record in this plan.
  const prior = [...history].reverse().find(m=>m.contextKey.includes(plan.id) && plan.candidates.some(c=>mentionsRecord(m.question,c.entry.major.id) || m.question.includes(c.entry.school.name)))
  const priorRecords = prior ? plan.candidates.filter(c=>mentionsRecord(prior.question,c.entry.major.id)) : []
  const referenced = !named.length && /这所|它|这条|这个/.test(question) && prior ? (priorRecords.length ? priorRecords : plan.candidates.filter(c=>prior.question.includes(c.entry.school.name))) : []
  const chosen = named.length ? named : referenced
  if (assessmentQuestion.test(question)) {
    if (chosen.length) return chosen.slice(0,4).map(({entry,assessment})=>{
      if (!assessment) return `${entry.school.name} · ${entry.major.id}：请重新生成方案以读取分层结果。`
      const annual = assessment.years.filter(y=>y.cutoff !== null || y.admissionScore !== null).map(y=>{
        const metrics = [y.cutoff !== null ? `复试线 ${y.cutoff}` : '', y.admissionMetric ? `${y.admissionMetric} ${y.admissionScore} 分` : '',
          y.admissionDifference !== null ? `录取分差 ${y.admissionDifference} 分` : '',
          y.scopeNote || y.subjectShortfalls.join('、') || (y.passes === true ? '达到已收录要求' : y.passes === false ? '未达到已收录要求' : '')].filter(Boolean)
        return `${y.year} 年：${metrics.join('，')}。`
      })
      return `${entry.school.name} · ${entry.major.id}｜${assessment.band}${assessment.evidenceLevel ? ` · ${assessment.evidenceLevel}` : ''}。${assessment.reason}\n${[...annual, ...assessment.checks].join('\n')}`
    }).join('\n\n')
    const shortlist = buildShortlist(plan.candidates)
    const counts = shortlistBands.map(band=>`${band} ${shortlist[band].length} 所`)
    const eligible = shortlistBands.slice(0,3).some(band=>shortlist[band].length > 0)
    const requested = shortlistBands.filter(band=>question.includes(band.slice(0,2)))
    if (requested.length === 1) {
      const band = requested[0]!
      const list = shortlist[band].map(candidate=>`${candidate.entry.school.name} · ${candidate.entry.major.name}`)
      if (list.length) return `${band}共 ${list.length} 所。\n${list.join('\n')}\n展开卡片可查看逐年明细。`
    }
    if (!eligible && shortlist.待评估.length) {
      const reasons = [...new Set(shortlist.待评估.map(candidate=>candidate.assessment?.reason).filter(Boolean))]
      return `${counts.join('，')}。${reasons.join('')}待评估名单优先保留符合偏好、可补充核对历年资料的学校。`
    }
    return `${counts.join('，')}。档位结合模考、历年复试线的波动和已收录录取成绩。科目未核实的结果会标为分数初筛。展开候选卡片可查看逐年明细。`
  }
  if (chosen.length && /年份|几年|历年|三年|趋势|涨跌|资料范围/.test(question)) return chosen.slice(0,4).map(c=>{
    const h=c.evidence?.history ?? c.coverage
    if(!h)return `${c.entry.school.name} · ${c.entry.major.id}：历年资料尚未读取，请重新生成方案。`
    const gaps = c.evidence?.history.missingFieldsByYear ?? {}
    return `${c.entry.school.name} · ${c.entry.major.id}：录取年度 ${yearRange(h.recordedAdmissionYears)}；计划年度 ${yearRange(h.recordedPlanYears)}。缺失录取年度：${h.missingAdmissionYears.join('、') || '未发现缺失年度'}。\n${Object.entries(gaps).map(([year,fields])=>`${year} 年缺失字段：${fields.join('、') || '常用字段有记录，仍需核对口径'}`).join('\n')}\n展开候选条目的历年资料可逐年查看缺失字段、数值和原文。`
  }).join('\n\n')
  if (chosen.length) return chosen.slice(0,4).map(c=>`${c.entry.school.name} · ${c.entry.college.name} · ${c.entry.major.name}（${c.entry.major.id}）\n入选依据：${c.reasons.join('')}\n${c.entry.ref.dataYear || '未标注'} 年复试线：${chartScore(c.entry,'复试线') ?? '暂无可比值'}；${c.entry.ref.planYear || '未标注'} 年拟招生人数：${displayField(fieldFor(c.entry,'拟招生人数',true))}。\n需注意：${c.risks.join('')}`).join('\n\n')
  if (/理由|推荐|为什么|依据|适合/.test(question)) return `本次检索 ${plan.searchedSchoolCount} 所院校，找到 ${plan.schoolCount} 所院校的 ${plan.candidates.length} 个专业。以专业、报考类型、学习方式和明确的科目条件筛选；目标院校、地区、层次及可比模考结果用于安排顺序。${englishAssessment(form)}`
  if (/风险|核对|注意/.test(question)) return '请核对目标年份公告、报考资格、统考计划，以及共同计划、零值、调剂和待核对说明。'
  return `我会围绕当前 ${plan.candidates.length} 个候选条目回答。可以输入学校名称和专业记录 ID，询问“为什么入选”“有哪些风险”或“和另一所的差异”。当前使用规则解读；超出资料范围的问题需要进一步查阅院校公告，暂不生成无依据结论。`
}
