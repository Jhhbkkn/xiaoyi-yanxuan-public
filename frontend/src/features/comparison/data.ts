import type { PreviewCollege, PreviewField, PreviewMajor, PreviewSchool } from '@/api/preview'
import { workspaceMinDataYear } from '@/api/modules/workspace'
import { displayField, numericField, totalScore } from '@/utils/admissionMetrics'

export interface ComparisonRef { school: string; college: string; campus: string; majorId: string; dataYear: number | null; planYear: number | null }
export interface ComparisonEntry { ref: ComparisonRef; school: PreviewSchool; college: PreviewCollege; major: PreviewMajor }
export type ComparisonGroup = 'basic' | 'subjects' | 'admission' | 'scope'
export interface ComparisonRow { key: string; label: string; group: ComparisonGroup; field?: string; value?: (entry: ComparisonEntry) => string; score?: boolean }
export function latestYear(major: PreviewMajor, label: string): number | null {
  if(workspaceMinDataYear.value===null)return null
  const minimum=workspaceMinDataYear.value
  const years = Object.keys(major.fields).filter(key => new RegExp(`^\\d{2}${label}$`).test(key)).map(key => 2000 + Number(key.slice(0, 2))).filter(year => year >= minimum)
  return years.length ? Math.max(...years) : null
}
export function toEntry(school: PreviewSchool, college: PreviewCollege, major: PreviewMajor): ComparisonEntry {
  return { school, college, major, ref: { school: school.name, college: college.name, campus: college.campus || '', majorId: major.id, dataYear: Math.max(...['复试线', '复试人数', '录取人数', '拟录取均分'].map(label => latestYear(major, label) || 0)) || null, planYear: latestYear(major, '拟招生人数') } }
}
export function refKey(ref: ComparisonRef): string { return JSON.stringify([ref.school, ref.college, ref.campus, ref.majorId, ref.dataYear, ref.planYear]) }
/** 身份键：学校 + 学院 + 校区 + 专业记录 ID，年份不参与判重。 */
export function identityKey(ref: ComparisonRef): string { return JSON.stringify([ref.school, ref.college, ref.campus || '', ref.majorId]) }
export function readRefs(value: unknown): ComparisonRef[] {
  if (!Array.isArray(value)) return []
  const refs: ComparisonRef[] = []
  for (const item of value) {
    if (!item || typeof item !== 'object') continue
    if (!['school', 'college', 'majorId'].every(key => typeof item[key] === 'string' && item[key].trim() && item[key].length <= 300)) continue
    const year = (v: unknown) => v === null || (Number.isInteger(v) && Number(v) >= 2000 && Number(v) <= 2099)
    if (typeof item.campus !== 'string' || !year(item.dataYear) || !year(item.planYear)) continue
    const ref = { school: item.school, college: item.college, campus: item.campus, majorId: item.majorId, dataYear: item.dataYear, planYear: item.planYear } as ComparisonRef
    if (!refs.some(current => identityKey(current) === identityKey(ref))) refs.push(ref)
    if (refs.length === 4) break
  }
  return refs
}
export function resolveEntry(ref: ComparisonRef, school: PreviewSchool): ComparisonEntry | null {
  if (school.name !== ref.school) return null
  const college = school.colleges.find(c => c.name === ref.college && (c.campus || '') === ref.campus)
  const major = college?.majors.find(m => m.id === ref.majorId)
  if (!college || !major) return null
  const entry = toEntry(school, college, major)
  return refKey(entry.ref) === refKey(ref) ? entry : null
}
export const schoolRegion = (school: PreviewSchool) => [...new Set([school.province, school.city].filter(Boolean))].join(' · ')
export const schoolLevels = (school: PreviewSchool) => [school.is985 && '985', school.is211 && '211', school.isDoubleFirstClass && '双一流', !school.is985 && !school.is211 && '双非'].filter(Boolean).join(' · ')
export function fieldFor(entry: ComparisonEntry, label: string, plan = false): PreviewField | undefined {
  const year = plan ? entry.ref.planYear : entry.ref.dataYear
  return year ? entry.major.fields[`${String(year).slice(-2)}${label}`] : undefined
}
export function fieldNotes(entry: ComparisonEntry, key: string): string[] {
  const field = entry.major.fields[key]
  return [...new Set([field?.shared ? `共同口径：${field.shared}` : '', field?.status?.includes('待核对') ? field.status : '', field?.detail?.adminCorrection ? `原始记录：${field.detail.originalRaw ?? '未记录'}；修正原因：${field.detail.adminCorrection.reason}；核对来源：${field.detail.adminCorrection.sourceUrl}` : '', ...(entry.major.crossFields || []).filter(span => span.fields.includes(key)).map(span => `跨列原文 ${span.raw}；${span.description || '字段归属待核对'}`)].filter(Boolean))]
}
export function rowFieldKey(entry: ComparisonEntry, row: ComparisonRow): string | null {
  if (!row.field) return null
  const year = row.key === 'plan' ? entry.ref.planYear : entry.ref.dataYear
  return year ? `${String(year).slice(-2)}${row.field}` : null
}
export function rowValue(entry: ComparisonEntry, row: ComparisonRow): string {
  if (row.value) return row.value(entry)
  const key = rowFieldKey(entry, row)
  return key ? displayField(entry.major.fields[key]) : '暂无资料'
}
export function chartScore(entry: ComparisonEntry, metric: '复试线' | '拟录取均分'): number | null {
  const year = entry.ref.dataYear
  const key = year ? `${String(year).slice(-2)}${metric}` : ''
  if (!key || fieldNotes(entry, key).length) return null
  const score = totalScore(entry.major.fields[key])
  return score !== null && score > 0 ? score : null
}
export const comparisonRows: ComparisonRow[] = [
  { key: 'level', label: '院校层次', group: 'basic', value: e => schoolLevels(e.school) },
  { key: 'location', label: '所在地区', group: 'basic', value: e => schoolRegion(e.school) || '暂无资料' },
  { key: 'college', label: '招生学院', group: 'basic', value: e => e.college.name },
  { key: 'campus', label: '校区', group: 'basic', value: e => e.college.campus || '原资料未单列' },
  { key: 'major', label: '专业／方向原文', group: 'basic', value: e => e.major.name },
  { key: 'code', label: '专业代码', group: 'basic', value: e => e.major.code || (e.major.codeRaw ? `${e.major.codeRaw}（待核对）` : '暂无资料') },
  { key: 'degree', label: '学位类型', group: 'basic', value: e => e.major.degree || '原资料未单列' },
  { key: 'mode', label: '学习方式', group: 'basic', value: () => '原资料未单列' },
  { key: 'public', label: '公共课组合（原文）', group: 'subjects', value: e => e.major.publicSubject || '暂无资料' },
  { key: 'subject', label: '专业课代码／名称', group: 'subjects', value: e => [e.major.subject, e.major.subjectName, e.major.subjectYear ? `${e.major.subjectYear} 年标注` : ''].filter(Boolean).join(' · ') || '暂无资料' },
  { key: 'subjectYear', label: '专业课标注年份', group: 'subjects', value: e => e.major.subjectYear ? `${e.major.subjectYear} 年` : '原资料未标注' },
  { key: 'subjectBasis', label: '专业课资料依据', group: 'subjects', value: e => e.major.subjectBasis || '暂无资料' },
  { key: 'plan', label: '拟招生人数', group: 'admission', field: '拟招生人数' },
  { key: 'unified', label: '统考计划人数', group: 'admission', value: () => '原资料未单列' },
  { key: 'cutoff', label: '复试线（总分）', group: 'admission', field: '复试线', score: true },
  { key: 'entrants', label: '复试人数', group: 'admission', field: '复试人数' },
  { key: 'admitted', label: '录取人数（原文）', group: 'admission', field: '录取人数' },
  { key: 'ratio', label: '复录比（原文）', group: 'admission', field: '复录比' },
  { key: 'mean', label: '拟录取均分', group: 'admission', field: '拟录取均分', score: true },
  { key: 'entrantMean', label: '进入复试各科／总分均分', group: 'admission', field: '进复单科及总分均分' },
  { key: 'remark', label: '原资料备注', group: 'scope', value: e => displayField(e.major.fields['备注']) },
  { key: 'record', label: '资料记录 ID', group: 'scope', value: e => e.major.id },
  { key: 'year', label: '数据年份', group: 'scope', value: e => `录取：${e.ref.dataYear || '未标注'}；计划：${e.ref.planYear || '未标注'}` },
]
export function warningsFor(entries: ComparisonEntry[]): string[] {
  const warnings: string[] = []
  if (new Set(entries.map(e => e.ref.dataYear)).size > 1) warnings.push('录取数据年份不同：请分别查看年份，本页不把不同年份的数据放在同一图中排名。')
  if (new Set(entries.map(e => e.ref.planYear)).size > 1) warnings.push('拟招生计划年份不同，请核对各条目的计划年份。')
  const knownDegrees = entries.map(e => e.major.degree).filter(Boolean)
  if (new Set(knownDegrees).size > 1) warnings.push('学位类型不同，请分别核对学硕与专硕的报考条件。')
  if (entries.some(e => !e.major.degree)) warnings.push('部分条目未单列学位类型和学习方式，不能确认报考口径完全一致。')
  if (new Set(entries.map(e => `${e.major.publicSubject || '?'}|${e.major.subject || '?'}`)).size > 1) warnings.push('考试科目组合存在差异或缺失，不能只按总分直接判断备考难度。')
  for (const e of entries) {
    if (e.major.subjectYear && e.ref.dataYear && e.major.subjectYear !== e.ref.dataYear) warnings.push(`${e.school.name} · ${e.major.id}：专业课标注为 ${e.major.subjectYear} 年，录取数据为 ${e.ref.dataYear} 年，请核对科目适用年份。`)
    if (e.major.subjectPending || /用户规则|用户指定/.test(e.major.subjectBasis || '')) warnings.push(`${e.school.name} · ${e.major.id}：专业课代码含补记规则或待核对信息，请核对招生公告。`)
    const remark = displayField(e.major.fields['备注'])
    if (/取消招生|停止招生|停招|暂停招生|不招/.test(remark)) warnings.push(`${e.school.name} · ${e.major.id}：原资料备注「${remark}」，请先核对适用年份及招生状态。`)
    const zero = numericField(fieldFor(e, '拟招生人数', true))
    if (zero === 0) warnings.push(`${e.school.name} · ${e.major.id}：${e.ref.planYear} 年拟招生人数原文为 0，请先核对是否停招或属于其他口径。`)
    const notes = Object.entries(e.major.fields).filter(([key]) => (e.ref.dataYear !== null && key.startsWith(String(e.ref.dataYear).slice(-2))) || (e.ref.planYear !== null && key.startsWith(String(e.ref.planYear).slice(-2)))).flatMap(([key]) => fieldNotes(e, key))
    if (notes.length) warnings.push(`${e.school.name} · ${e.major.id}：${[...new Set(notes)].join('；')}`)
  }
  return [...new Set(warnings)]
}
export interface Insight { title: string; text: string }
export function insightsFor(entries: ComparisonEntry[]): Insight[] {
  if (!entries.length) return []
  const subjects = entries.map(e => `${e.school.name}（${e.major.id}）：公共课 ${e.major.publicSubject || '未提供'}，专业课 ${e.major.subject || '未提供'}${e.major.subjectYear ? `（${e.major.subjectYear} 年标注）` : ''}`)
  const values = entries.map(e => ({ e, value: chartScore(e, '复试线') }))
  const valid = values.filter((item): item is { e: ComparisonEntry; value: number } => item.value !== null)
  const sameYear = new Set(entries.map(e => e.ref.dataYear)).size === 1
  return [
    { title: '考试科目', text: subjects.join('；') + '。公共课组合保留原文，不擅自展开成逐科代码。' },
    { title: '分数参考', text: sameYear && valid.length >= 2 ? `${entries[0]!.ref.dataYear} 年可核对的复试线为 ${valid.map(item => `${item.e.school.name} ${item.value} 分`).join('、')}。复试线是该年入围门槛，不能据此得出录取概率或总体难度排名。` : '当前可直接比较的同年复试线不足两条，暂不做分数高低结论。' },
    { title: '招生计划', text: entries.map(e => `${e.school.name}（${e.major.id}）${e.ref.planYear || '未标年份'} 年拟招生人数：${displayField(fieldFor(e, '拟招生人数', true))}${e.ref.planYear && fieldNotes(e, `${String(e.ref.planYear).slice(-2)}拟招生人数`).length ? `（${fieldNotes(e, `${String(e.ref.planYear).slice(-2)}拟招生人数`).join('；')}）` : ''}`).join('；') + '。拟招生人数不等于统考计划，也不等于实际录取人数。' },
    { title: '数据边界', text: '本页指标按所标年份比较；向小怡追问时会读取当前专业全部已收录年份与补充资料。缺失年份、口径不一致或待核对的数据不用于推断趋势。' },
  ]
}
export function answerQuestion(question: string, entries: ComparisonEntry[]): string {
  const trimmed = question.trim()
  if (/^(你是谁|你叫什么|介绍一下自己|你好|嗨|哈喽|在吗|在不在)[？?！!~～。]*$/i.test(trimmed)) {
    return '我是小怡呀～登录后就可以直接和我自由聊天啦，也可以先挑几所学校进来，我帮你一起看资料。'
  }
  if (!entries.length) return '先挑几所想看的学校加进来，或者登录后直接和我聊备考也行呀～'
  const insights = insightsFor(entries)
  if (/科目|408|自命题|英语|数学|专业课/.test(question)) return insights[0]!.text + ' 同时请查看表格中的专业课依据及标注年份。'
  if (/趋势|推免|概率|适合|稳妥|冲刺/.test(question)) return '现有资料不足以给出趋势、推免影响、个人录取概率或冲稳保结论。' + insights[3]!.text
  if (/风险|核对|注意|口径/.test(question)) return warningsFor(entries).join('\n') || '当前未发现字段口径提示，但资料中的缺失项仍需核对院校公告。'
  if (/分数|复试线|均分|\d+分/.test(question)) return insights[1]!.text
  if (/招生|人数|计划|录取/.test(question)) return insights[2]!.text
  return '目前我能解读已选条目的考试科目、复试线、招生计划和资料口径。生成式 AI 对话尚未开放，可以选择下方的问题查看数据解读。'
}
