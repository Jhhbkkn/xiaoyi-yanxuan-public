import type { AssistantPayload, AssistantRecord } from '../../api/modules/assistant'
import type { AssistantMessage } from '../../stores/assistant'
import type { ComparisonEntry } from '../comparison/data'
import { normalizeForm, type SelectionForm } from '../recommendation/form'

export function evidenceRef(entry: ComparisonEntry): AssistantRecord {
  return { recordId: entry.major.id, school: entry.school.name, college: entry.college.name, campus: entry.ref.campus,
    dataYear: entry.ref.dataYear, planYear: entry.ref.planYear }
}
export function studyContext(form: SelectionForm): AssistantPayload['study'] {
  const normalized = normalizeForm(form)
  return { ...normalized, school: normalized.school[0] || '',
    targetMajor: normalized.targetMajor.slice(0,10), targetRegion: normalized.targetRegion.slice(0,10), targetSchool: normalized.targetSchool.slice(0,10),
    tiers: normalized.tiers.slice(0,10), priorities: normalized.priorities.slice(0,10), selfAssessment: normalized.selfAssessment.slice(0,10),
    // Only visible CET/custom-subject answers are sent; stale hidden values are not personal context.
    cet4Score: ['通过四级','通过六级'].includes(normalized.english) ? normalized.cet4Score : '',
    cet6Score: normalized.english === '通过六级' ? normalized.cet6Score : '',
    customSubject: normalized.examSubjects[3] === '自命题' ? normalized.customSubject : '',
    otherEnglishSubject: normalized.examSubjects[1] === '其他' ? normalized.otherEnglishSubject : '' }
}
export function currentHistory(history: AssistantMessage[], contextKey?: string): AssistantPayload['history'] {
  return history.filter(message => (contextKey === undefined || message.contextKey === contextKey)
    && message.state !== 'pending' && message.state !== 'error' && message.question.trim() && message.answer.trim())
    .slice(-6).map(message => ({ question: message.question.slice(0,500), answer: message.answer.slice(0,2000), context: message.context?.slice(0,500) }))
}
export function mentionsRecord(text: string, id: string): boolean {
  const escaped = id.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
  return new RegExp(`(?<![A-Za-z0-9_-])${escaped}(?![A-Za-z0-9_-])`).test(text)
}
export function candidateEvidence(entries: ComparisonEntry[], question: string, history: AssistantMessage[], contextKey?: string): ComparisonEntry[] {
  const matching = (text: string) => {
    const exact = entries.filter(entry => mentionsRecord(text, entry.major.id))
    return exact.length ? exact : entries.filter(entry => text.includes(entry.school.name))
  }
  const named = matching(question)
  if (named.length) return named.slice(0,4)
  if (/它|这所|这个|这条|为什么|风险|科目/.test(question)) {
    const prior = [...history].reverse().find(message => (contextKey === undefined || message.contextKey === contextKey)
      && message.state !== 'error' && message.state !== 'pending' && matching(message.question).length)
    if (prior) return matching(prior.question).slice(0,4)
  }
  return entries.slice(0,4)
}

// A selection conversation continues across steps; evidence always comes from the current plan.
export function selectionPayload(form: SelectionForm, step: number, entries: ComparisonEntry[], question: string, history: AssistantMessage[]): AssistantPayload {
  const study = studyContext(form)
  const targetYear = typeof study.examYear === 'string' && /^20\d{2}$/.test(study.examYear) ? Number(study.examYear) : null
  if (targetYear === null) study.examYear = '' // An unfinished year must not prevent chatting while filling in the form.
  return { scope: 'selection', step, question, targetYear, study,
    records: candidateEvidence(entries, question, history).map(evidenceRef),
    history: currentHistory(history), candidateCount: entries.length }
}
