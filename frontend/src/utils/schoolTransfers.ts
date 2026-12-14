import type { AnnualSupplement, PreviewSchool, SchoolSupplement, TransferAdmission } from '@/api/preview'
import { annualAdmissionSummary } from './admissionMetrics'
import { withAnnualSnapshotRows } from './annualSnapshotRows'
import type { TransferDisplayRecord } from './transferEvidence'

export function schoolTransferRecords(school: PreviewSchool, supplement: SchoolSupplement): TransferAdmission[] {
  const annual = new Map<string, AnnualSupplement>()
  const key = (row: AnnualSupplement) => JSON.stringify([row.recordId, row.year, row.direction || ''])
  for (const row of supplement.annual) annual.set(key(row), row)
  for (const college of school.colleges) {
    for (const major of college.majors) {
      const rows = withAnnualSnapshotRows(supplement.annual.filter(row => row.recordId === major.id), major,
        [college.name, college.campus].filter(Boolean).join(' · '))
      for (const row of rows) annual.set(key(row), row)
    }
  }
  const records = (supplement.transfers ?? []).map(record => {
    const row = [...annual.values()].find(item => item.recordId === record.recordId && item.year === record.year)
    return { ...record, collegeRaw: row?.collegeRaw, majorRaw: [row?.majorRaw, row?.directionRaw].filter(Boolean).join(' · ') || undefined }
  })
  const covered = new Set(records.filter(record => record.recordId).map(record => JSON.stringify([record.recordId, record.year])))
  for (const row of annual.values()) {
    if (covered.has(JSON.stringify([row.recordId, row.year]))) continue
    const summary = annualAdmissionSummary(row)
    const onlyTransfer = !row.sharedFieldRefs?.actualAdmittedRaw
      ? (row.actualAdmittedRaw ?? '').trim().match(/^(\d+)\s*[（(]?\s*调剂\s*[）)]?$/) : null
    const count = summary.transfer ?? onlyTransfer?.[1]
    if (count == null) continue
    records.push({ id: `annual-${key(row)}`, recordId: row.recordId, year: row.year, admittedRaw: count,
      raw: `录取人数原文：${row.actualAdmittedRaw ?? row.admittedRaw ?? ''}`, source: row.source,
      collegeRaw: row.collegeRaw, majorRaw: [row.majorRaw, row.directionRaw].filter(Boolean).join(' · '),
      status: '招生人数表' })
  }
  return records
}

export function groupSchoolTransfers(records: TransferDisplayRecord[]) {
  const groups = new Map<number | null, Map<string, Map<string, { name: string; records: TransferDisplayRecord[] }>>>()
  const unbound: TransferDisplayRecord[] = []
  for (const record of records) {
    if (!record.recordId && !record.displayOnly) { unbound.push(record); continue }
    const year = groups.get(record.year) ?? new Map()
    groups.set(record.year, year)
    const collegeName = record.collegeRaw || '学院未注明'
    const college = year.get(collegeName) ?? new Map()
    year.set(collegeName, college)
    const majorKey = JSON.stringify([record.recordId, record.majorRaw || ''])
    const major = college.get(majorKey) ?? { name: record.majorRaw || '专业名称未注明', records: [] }
    college.set(majorKey, major)
    major.records.push(record)
  }
  return {
    years: [...groups].sort(([a], [b]) => (b ?? 0) - (a ?? 0)).map(([year, colleges]) => ({ year,
      colleges: [...colleges].map(([name, majors]) => ({ name, majors: [...majors].map(([key, major]) => ({ key, ...major })) })),
    })),
    unbound: [...unbound].sort((a, b) => (b.year ?? 0) - (a.year ?? 0)),
  }
}
