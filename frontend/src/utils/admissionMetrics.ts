import type { AnnualSupplement, PreviewField } from '../api/preview'

// 招生表含调剂的实际录取与录取表中的人数、分数分别展示，不能互相覆盖。
export function annualAdmissionSummary(row: AnnualSupplement) {
  const raw = row.actualAdmittedRaw?.trim() || null
  if (row.structuredProvenance) {
    const stored = row.admissionBreakdown
    return { total: stored?.totalRaw ?? null, breakdown: raw && stored?.totalRaw && raw !== stored.totalRaw ? raw : null,
      firstChoice: stored?.firstChoiceRaw ?? null, transfer: stored?.transferRaw ?? null,
      scope: row.population || stored?.scope || '录取表' }
  }
  const transfer = raw?.match(/^(\d+)\s*\+\s*(\d+)\s*[（(]?\s*调剂\s*[）)]?$/)
  const shared = row.sharedFieldRefs?.actualAdmittedRaw
  const total = !shared && transfer ? Number(transfer[1]) + Number(transfer[2]) : null
  const firstChoice = transfer && !shared && !row.sharedFieldRefs?.admittedRaw
    && row.admittedRaw?.trim() === transfer[1]
  return {
    total: row.admissionBreakdown?.totalRaw ?? (total === null ? raw : String(total)),
    breakdown: row.admissionBreakdown?.totalRaw && raw && row.admissionBreakdown.totalRaw !== raw ? raw : total === null ? null : raw,
    firstChoice: row.admissionBreakdown?.firstChoiceRaw ?? (transfer && !shared ? transfer[1] : null),
    transfer: row.admissionBreakdown?.transferRaw ?? (transfer && !shared ? transfer[2] : null),
    scope: row.population || row.admissionBreakdown?.scope || (firstChoice ? '一志愿' : '录取表'),
  }
}

export function displayField(field?: PreviewField): string {
  const value = field?.raw == null ? '' : String(field.raw).trim()
  return !value || ['/', '-', '—'].includes(value) ? '暂无数据' : value
}

// 带范围、调剂、全院等说明的值保留原文，不擅自转换为单一数值。
export function numericField(field?: PreviewField): number | null {
  if (field?.status?.includes('待核对')) return null
  const value = displayField(field)
  return /^\d+(\.\d+)?$/.test(value) ? Number(value) : null
}

export function scoreParts(field?: PreviewField): (number | null)[] {
  if (field?.status?.includes('待核对')) return Array(5).fill(null)
  const parts = displayField(field).split(/[／/]/)
  const limits = [100, 100, 150, 150, 500]
  if (parts.length !== 5) return limits.map(() => null)
  return parts.map((part, index) => {
    const value = numericField({ raw: part.trim(), shared: null })
    return value !== null && value <= limits[index]! ? value : null
  })
}

export function totalScore(field?: PreviewField): number | null {
  if (field?.status?.includes('待核对')) return null
  const value = field?.detail?.总分数值 ?? field?.detail?.单科及总分?.总分 ?? numericField(field) ?? scoreParts(field)[4] ?? null
  return value !== null && Number.isFinite(value) && value >= 0 && value <= 500 ? value : null
}

export function subjectScores(field?: PreviewField): { name: string; max: number; value: number | null }[] {
  const parts = scoreParts(field)
  const standard = ['政治', '英语', '数学', '专业课'].map((name, index) => ({ name, max: index < 2 ? 100 : 150, value: parts[index] ?? null }))
  const structured = field?.detail?.单科及总分
  if (!structured || field?.status?.includes('待核对') || !('临床医学综合能力' in structured)) return standard
  // 三科考试没有数学和第四科，原表中的0占位不作为一科绘图。
  return ['政治', '英语', '临床医学综合能力'].map(name => {
    const max = name === '临床医学综合能力' ? 300 : 100
    const value = structured[name] ?? null
    return { name, max, value: value !== null && Number.isFinite(value) && value >= 0 && value <= max ? value : null }
  })
}

export function admissionRate(entrants?: PreviewField, admitted?: PreviewField): number | null {
  if (entrants?.shared || admitted?.shared) return null
  const from = numericField(entrants)
  const to = numericField(admitted)
  if (from === null || to === null || !Number.isInteger(from) || !Number.isInteger(to) || from <= 0 || to > from) return null
  return Math.round(to / from * 1000) / 10
}
