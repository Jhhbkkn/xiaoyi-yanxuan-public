import type { AssessmentBand } from '@/api/modules/sourceEvidence'
import type { SelectionCandidate } from './plan'

export const referenceBands = ['冲刺参考', '稳妥参考', '保底参考'] as const
export const shortlistBands = [...referenceBands, '待评估'] as const
export const shortlistTabs = ['综合候选', ...shortlistBands] as const
export type ShortlistTab = typeof shortlistTabs[number]
export const referenceLimit = 8
export const pendingLimit = 5
const overviewLimit = 10

function distinctSchools(candidates: SelectionCandidate[], limit: number): SelectionCandidate[] {
  const found = new Set<string>()
  const result: SelectionCandidate[] = []
  for (const candidate of candidates) {
    const name = candidate.entry.school.name
    if (found.has(name)) continue
    found.add(name)
    result.push(candidate)
    if (result.length === limit) break
  }
  return result
}

function reviewableYears(candidate: SelectionCandidate): number {
  return candidate.assessment?.years.filter(year => year.passes != null || year.canConfirm).length ?? 0
}

export function buildShortlist(candidates: SelectionCandidate[]): Record<ShortlistTab, SelectionCandidate[]> {
  const byBand: Record<AssessmentBand, SelectionCandidate[]> = { 冲刺参考: [], 稳妥参考: [], 保底参考: [], 待评估: [] }
  for (const candidate of candidates) byBand[candidate.assessment?.band ?? '待评估'].push(candidate)

  const pending = byBand.待评估.sort((a,b) =>
    Number(!!b.preference?.named) - Number(!!a.preference?.named)
    || Number(!!b.preference?.primary) - Number(!!a.preference?.primary)
    || reviewableYears(b) - reviewableYears(a)
    || (b.coverage?.recordedAdmissionYears.length ?? 0) - (a.coverage?.recordedAdmissionYears.length ?? 0))

  const selected = {
    冲刺参考: distinctSchools(byBand.冲刺参考, referenceLimit),
    稳妥参考: distinctSchools(byBand.稳妥参考, referenceLimit),
    保底参考: distinctSchools(byBand.保底参考, referenceLimit),
    待评估: distinctSchools(pending, pendingLimit),
  }

  // Show a balanced overview when multiple tiers have results. Within each tier use the existing ranking.
  const overview: SelectionCandidate[] = []
  for (let index = 0; index < referenceLimit; index++) {
    for (const band of ['稳妥参考', '冲刺参考', '保底参考'] as const) {
      const candidate = selected[band][index]
      if (candidate) overview.push(candidate)
    }
  }
  return { ...selected, 综合候选: overview.length ? distinctSchools(overview, overviewLimit) : selected.待评估 }
}
