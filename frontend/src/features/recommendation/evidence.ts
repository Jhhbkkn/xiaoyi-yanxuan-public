import { getAssessmentSummaries, type EvidenceContext, type EvidenceSummary } from '@/api/modules/sourceEvidence'
import type { SelectionPlan } from './plan'
import type { SelectionForm } from './form'

export function yearRange(years: number[]): string {
  const sorted = [...new Set(years)].sort((a,b)=>a-b)
  if (!sorted.length) return '未收录'
  return sorted.length > 1 && sorted.at(-1)! - sorted[0]! + 1 === sorted.length
    ? `${sorted[0]}—${sorted.at(-1)}` : sorted.join('、')
}
export async function loadPlanEvidence(plan: SelectionPlan, read: (ids: string[], form: SelectionForm) => Promise<EvidenceContext<EvidenceSummary>> = getAssessmentSummaries, current = () => true): Promise<SelectionPlan> {
  const batchSize = 50
  const bySchool = [...plan.candidates].sort((a,b)=>a.entry.school.name.localeCompare(b.entry.school.name))
  const batches = Array.from({length: Math.ceil(bySchool.length/batchSize)}, (_,i)=>bySchool.slice(i*batchSize,(i+1)*batchSize))
  let next = 0
  await Promise.all(Array.from({length: Math.min(3,batches.length)}, async () => {
    while (current()) {
      const batch = batches[next++]
      if (!batch) return
      const context = await read(batch.map(c=>c.entry.major.id), plan.form)
      for (const candidate of batch) {
        const evidence = context.entries.find(e=>e.identity.recordId === candidate.entry.major.id)
        const assessment = context.assessments?.[candidate.entry.major.id]
        if (!evidence || evidence.identity.school !== candidate.entry.school.name || evidence.identity.college !== candidate.entry.college.name
          || (evidence.identity.campus || '') !== candidate.entry.ref.campus || !evidence.history || !assessment) throw new Error('专业资料或评估结果读取失败，请重新生成方案')
        candidate.coverage = evidence.history
        candidate.assessment = assessment
        const history = evidence.history
        candidate.risks.push(`已有录取年度：${yearRange(history.recordedAdmissionYears)}；计划年度：${yearRange(history.recordedPlanYears)}。${history.missingAdmissionYears.length ? `缺失录取年度：${history.missingAdmissionYears.join('、')}。` : ''}各年度缺失字段与原始口径须分别核对。`)
      }
    }
  }))
  return plan
}
