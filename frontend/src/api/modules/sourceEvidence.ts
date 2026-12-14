import { staticDemo } from '../staticDemo'
import { demoEvidence } from '../staticDemoEvidence'
import type { PreviewField, SchoolSupplement } from '../preview'
import type { SelectionForm } from '@/features/recommendation/form'

export interface EvidenceMetric {
  label: string; year: number | null; raw: string | null; availability: string; sharedScope: string | null;
  status: string | null; comparable: boolean; comparisonBlockers: string[]
}
export interface EvidenceYear { year: number; metrics: Record<string, EvidenceMetric> }
export interface AdmissionCoverage { recordedAdmissionYears: number[]; recordedPlanYears: number[]; missingAdmissionYears: number[] }
export interface EvidenceSummary {
  identity: { recordId: string; school: string; college: string; campus: string | null; dataYear: number | null; planYear: number | null }
  history: AdmissionCoverage
}
export interface SourceEvidence extends EvidenceSummary {
  history: AdmissionCoverage & {
    admissionYears: EvidenceYear[]; planYears: EvidenceYear[];
    expectedAdmissionYears: number[];
    missingFieldsByYear: Record<string, string[]>; recordedFields: Record<string, PreviewField>; supplement: SchoolSupplement
  }
}
export type AssessmentBand = '冲刺参考' | '稳妥参考' | '保底参考' | '待评估'
export interface AssessmentYear {
  year: number; cutoff: number | null; totalDifference: number | null; admissionScore: number | null;
  admissionMetric: string | null; admissionDifference: number | null; subjectShortfalls: string[];
  scopeNote: string | null; passes: boolean | null; canConfirm: boolean; confirmedByUser: boolean; completeSubjectLines: boolean; scoresOnly: boolean
}
export interface SelectionAssessment {
  band: AssessmentBand; reason: string; mockTotal: number | null; secondMockTotal: number | null;
  passedYears: number; comparableYears: number; verifiedSubjectYears: number;
  evidenceLevel: '分数初筛' | '逐科对照' | '资料待补'; cutoffMargin: number | null; years: AssessmentYear[]; checks: string[]
}
export interface EvidenceContext<T extends EvidenceSummary = SourceEvidence> { entries: T[]; schoolMaterials: Record<string, SchoolMaterials>; assessments: Record<string, SelectionAssessment> }
export interface SchoolMaterials {
  scopeNotice?: string
  sourceEvidence?: { pages?: Record<string, string> }
  subjects?: { raw?: string }[]
  scopedStatistics?: { year?: number; reason?: string; evidence?: { raw?: string } }[]
}
async function requestAssessment<T extends EvidenceSummary>(ids: string[], form: SelectionForm, summaryOnly: boolean, confirmedYears?: Record<string, number[]>): Promise<EvidenceContext<T>> {
  const { scores, secondMockScores, examSubjects, scoreFormat, studyMode } = form
  const customSubject = examSubjects[3] === '自命题' ? form.customSubject : ''
  const otherEnglishSubject = examSubjects[1] === '其他' ? form.otherEnglishSubject : ''
  const response = await fetch('/api/universities/source-records/selection-assessment', {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, cache: 'no-store',
    body: JSON.stringify({ recordIds: ids, targetYear: Number(form.examYear) || null, confirmedYears, summaryOnly,
      study: { scores, secondMockScores, examSubjects, customSubject, otherEnglishSubject, scoreFormat, studyMode } }),
  })
  if (!response.ok) throw new Error('历年资料读取失败')
  const body = await response.json() as { success: boolean; data: EvidenceContext<T> }
  if (!body.success || !Array.isArray(body.data?.entries)) throw new Error('历年资料读取失败')
  return body.data
}

export function getEntryEvidence(ids: string[], form: SelectionForm, confirmedYears?: Record<string, number[]>): Promise<EvidenceContext> {
  if (staticDemo) return Promise.resolve(demoEvidence(ids, form))
  return requestAssessment<SourceEvidence>(ids, form, false, confirmedYears)
}

export function getAssessmentSummaries(ids: string[], form: SelectionForm, confirmedYears?: Record<string, number[]>): Promise<EvidenceContext<EvidenceSummary>> {
  if (staticDemo) return Promise.resolve(demoEvidence(ids, form))
  return requestAssessment<EvidenceSummary>(ids, form, true, confirmedYears)
}
