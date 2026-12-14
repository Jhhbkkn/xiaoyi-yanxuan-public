import { scoreTotal, type SelectionForm } from '@/features/recommendation/form'
import { emptySupplement, schools } from './staticDemo'
import type { AssessmentYear, EvidenceContext, EvidenceMetric, SelectionAssessment, SourceEvidence } from './modules/sourceEvidence'

export function demoEvidence(ids: string[], form: SelectionForm): EvidenceContext {
  const context: EvidenceContext = { entries: [], schoolMaterials: {}, assessments: {} }
  const mockTotal = scoreTotal(form)
  const secondMockTotal = scoreTotal({ ...form, scores: form.secondMockScores })
  for (const school of schools) {
    for (const college of school.colleges) {
      for (const major of college.majors.filter(item => ids.includes(item.id))) {
        const metricsFor = (year: number) => {
          const prefix = String(year).slice(-2)
          const metrics: Record<string, EvidenceMetric> = {}
          for (const [key, field] of Object.entries(major.fields).filter(([key]) => key.startsWith(prefix))) {
            const label = key.slice(2)
            metrics[label] = { label, year, raw: String(field.raw), availability: 'RECORDED', sharedScope: null,
              status: null, comparable: false, comparisonBlockers: ['合成演示数据'] }
          }
          return { year, metrics }
        }
        const admissionYears = [2024, 2025].map(metricsFor)
        const planYears = [2026].map(metricsFor)
        const expectedAdmissionYears = [2024, 2025, 2026]
        const entry: SourceEvidence = {
          identity: { recordId: major.id, school: school.name, college: college.name, campus: college.campus || null, dataYear: 2025, planYear: 2026 },
          history: { recordedAdmissionYears: [2024, 2025], recordedPlanYears: [2026], missingAdmissionYears: [2026],
            admissionYears, planYears, expectedAdmissionYears, missingFieldsByYear: {}, recordedFields: major.fields, supplement: emptySupplement },
        }
        const years: AssessmentYear[] = admissionYears.map(({ year, metrics }) => {
          const cutoff = Number(metrics['复试线']!.raw)
          return { year, cutoff, totalDifference: mockTotal === null ? null : Math.round((mockTotal - cutoff) * 10) / 10,
            admissionScore: null, admissionMetric: null, admissionDifference: null, subjectShortfalls: [],
            scopeNote: '仅展示模考总分与虚构分数线的差值', passes: null, canConfirm: false, confirmedByUser: false,
            completeSubjectLines: false, scoresOnly: true }
        })
        const assessment: SelectionAssessment = {
          band: '待评估', reason: '演示数据仅用于展示筛选过程和历史分差。', mockTotal, secondMockTotal,
          passedYears: 0, comparableYears: 0, verifiedSubjectYears: 0, evidenceLevel: '资料待补', cutoffMargin: null,
          years, checks: ['模拟分数与招生计划不用于真实报考判断。'],
        }
        context.entries.push(entry)
        context.assessments[major.id] = assessment
      }
    }
  }
  return context
}
