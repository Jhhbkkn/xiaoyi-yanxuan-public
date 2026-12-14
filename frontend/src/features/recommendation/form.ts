export const educationTypes = ['普通本科', '专升本', '独立学院', '专科', '自考本科', '成人教育本科', '其他']
export const schoolTiers = ['985', '211', '双一流', '双非']
export const priorities = ['院校层次', '专业实力', '上岸难度', '所在城市', '就业发展', '招生规模']
export const selfAssessments = ['基础扎实', '提升空间大', '学习效率高', '自律性较强', '容易分心', '时间比较紧张']
export const subjects = ['政治', '英语', '数学', '专业课']
export const preparationSubjects = [
  { name: '英语', index: 1, options: ['英语一', '英语二', '暂未确定', '其他'] },
  { name: '数学', index: 2, options: ['数学一', '数学二', '数学三', '不考数学', '暂未确定'] },
  { name: '专业课', index: 3, options: ['408', '自命题', '暂未确定'] },
]
export const regions = ['北京', '天津', '河北', '山西', '内蒙古', '辽宁', '吉林', '黑龙江', '上海', '江苏', '浙江', '安徽', '福建', '江西', '山东', '河南', '湖北', '湖南', '广东', '广西', '海南', '重庆', '四川', '贵州', '云南', '西藏', '陕西', '甘肃', '青海', '宁夏', '新疆', '香港', '澳门', '台湾']
export function blankForm() {
  return {
    school: [] as string[], major: '', educationType: '', degree: '', graduation: '', english: '', cet4Score: '', cet6Score: '', foundation: '',
    examYear: '', applyType: '', studyMode: '', targetMajor: [] as string[], targetRegion: [] as string[],
    tiers: [] as string[], examPreference: '', priorities: [] as string[], targetSchool: [] as string[],
    scoreFormat: 'four', scores: ['', '', '', ''], secondMockScores: ['', '', '', ''], progress: ['', '', '', ''], hours: 6,
    targetScores: ['', '', '', ''], examSubjects: ['', '', '', ''], customSubject: '', otherEnglishSubject: '', preparationNotes: '', selfAssessment: [] as string[],
  }
}
export type SelectionForm = ReturnType<typeof blankForm>
export function normalizeForm(value: unknown): SelectionForm {
  const result = blankForm()
  if (!value || typeof value !== 'object' || Array.isArray(value)) return result
  const source = value as Record<string, unknown>
  for (const key of Object.keys(result) as (keyof SelectionForm)[]) {
    if (key === 'hours') {
      if (typeof source.hours === 'number' && Number.isFinite(source.hours)) result.hours = Math.min(12, Math.max(1, source.hours))
    } else if (key === 'scores' || key === 'secondMockScores' || key === 'progress' || key === 'targetScores' || key === 'examSubjects') {
      const items = source[key]
      if (Array.isArray(items)) result[key] = Array.from({ length: 4 }, (_, i) => typeof items[i] === 'string' ? items[i].slice(0, 30) : (key === 'scores' || key === 'secondMockScores' || key === 'targetScores') && typeof items[i] === 'number' && Number.isFinite(items[i]) ? String(items[i]) : '')
    } else if (Array.isArray(result[key])) {
      if (Array.isArray(source[key])) (result[key] as string[]) = [...new Set((source[key] as unknown[]).filter((v): v is string => typeof v === 'string').map(v => v.trim().slice(0, 100)).filter(Boolean))].slice(0, key === 'school' ? 1 : 50)
    } else if (typeof source[key] === 'string') (result[key] as string) = (source[key] as string).slice(0, 100)
  }
  result.scoreFormat = result.scoreFormat === 'three' ? 'three' : 'four'
  return result
}
export function scoreRows(form: SelectionForm) {
  return form.scoreFormat === 'three'
    ? [{ name: '政治', max: 100, index: 0 }, { name: '英语', max: 100, index: 1 }, { name: '专业综合', max: 300, index: 3 }]
    : subjects.map((name, index) => ({ name, max: index < 2 ? 100 : 150, index }))
}
export function scoreTotal(form: SelectionForm): number | null {
  const rows = scoreRows(form)
  if (rows.some(row => !String(form.scores[row.index] ?? '').trim() || !Number.isFinite(Number(form.scores[row.index])) || Number(form.scores[row.index]) < 0 || Number(form.scores[row.index]) > row.max)) return null
  return Math.round(rows.reduce((sum, row) => sum + Number(form.scores[row.index]), 0) * 10) / 10
}
export function validateStep(form: SelectionForm, step: number, year: number): string {
  if (step === 1) {
    if (!form.school.length || !form.major.trim()) return '请填写你的就读／毕业院校和专业。'
    if (form.educationType && !educationTypes.includes(form.educationType)) return '请选择有效的教育类型，或留空。'
    if (!['专科', '本科', '硕士研究生', '博士研究生', '其他'].includes(form.degree)) return '请选择学历层次。'
    if (!/^\d{4}$/.test(form.graduation) || +form.graduation < 1900 || +form.graduation > year + 20) return '请填写有效的四位毕业年份。'
    const languageError = validateEnglish(form)
    if (languageError) return languageError
  }
  if (step === 2) {
    if (!/^\d{4}$/.test(form.examYear) || +form.examYear < year || +form.examYear > year + 10) return '请选择本次报考的考研年份。'
    if (!['学硕', '专硕', '学硕/专硕'].includes(form.applyType) || !['全日制', '非全日制'].includes(form.studyMode)) return '请选择报考类型和学习方式。'
    if (!form.targetMajor.length) return '请至少选择一个目标专业。'
    if (form.tiers.some(t => !schoolTiers.includes(t))) return '请选择有效的院校层次，或留空。'
    if (!form.examPreference) return '请选择考试科目偏好。'
  }
  if (step === 3) {
    for (const row of scoreRows(form)) {
      const score = String(form.scores[row.index] ?? '').trim()
      if (score && (!Number.isFinite(Number(score)) || Number(score) < 0 || Number(score) > row.max)) return `${row.name}成绩请填写 0–${row.max} 之间的分数，或留空。`
      const second = String(form.secondMockScores[row.index] ?? '').trim()
      if (second && (!Number.isFinite(Number(second)) || Number(second) < 0 || Number(second) > row.max)) return `第二次模考的${row.name}请填写 0–${row.max} 之间的分数，或留空。`
    }
    for (const row of scoreRows(form)) {
      const score = String(form.targetScores[row.index] ?? '').trim()
      if (score && (!Number.isFinite(Number(score)) || Number(score) < 0 || Number(score) > row.max)) return `${row.name}目标分数请填写 0–${row.max} 之间的分数，或留空。`
    }
    if (!Number.isFinite(form.hours) || form.hours < 1 || form.hours > 12) return '每日学习时长请选择 1–12 小时。'
  }
  return ''
}

export function targetTotal(form: SelectionForm): number | null { return scoreTotal({ ...form, scores: form.targetScores }) }

export function preparedSubjectSummary(form: SelectionForm): string {
  return preparationSubjects.filter(row => form.examSubjects[row.index]).map(row => {
    const value = form.examSubjects[row.index]
    const detail = row.index === 3 && value === '自命题' ? form.customSubject : row.index === 1 && value === '其他' ? form.otherEnglishSubject : ''
    return `${row.name}：${value}${detail ? `（${detail}）` : ''}`
  }).join('；') || '未填'
}

function validateEnglish(form: SelectionForm): string {
  const four = form.english === '通过四级'
  const six = form.english === '通过六级'
  if (!four && !six) return ''
  for (const [name, value] of [['四级', form.cet4Score], ...(six ? [['六级', form.cet6Score]] : [])]) {
    if (value.trim() && (!/^\d+$/.test(value.trim()) || Number(value) < 0 || Number(value) > 710)) return `${name}成绩请填写 0–710 之间的整数。`
  }
  return ''
}
