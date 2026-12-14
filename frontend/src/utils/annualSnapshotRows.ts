import type { AnnualSupplement, PreviewField, PreviewMajor } from '@/api/preview'
import { displayField, totalScore } from './admissionMetrics'

export function withAnnualSnapshotRows(rows: AnnualSupplement[], major: PreviewMajor, college: string): AnnualSupplement[] {
  const fieldsByYear = new Map<number, NonNullable<AnnualSupplement['snapshotFields']>>()
  for (const [name, field] of Object.entries(major.fields)) {
    const match = /^(?:20)?(2[4-6])\s*年?\s*(.+)$/.exec(name)
    if (!match || (displayField(field) === '暂无数据' && !field.shared)) continue
    const year = 2000 + Number(match[1])
    const fields = fieldsByYear.get(year) ?? []
    fields.push({ label: match[2]!, field })
    fieldsByYear.set(year, fields)
  }

  const snapshots = Array.from(fieldsByYear, ([year, fields]): AnnualSupplement => {
    const find = (...labels: string[]): PreviewField | undefined =>
      fields.find(item => labels.includes(item.label))?.field
    const independent = (...labels: string[]) => {
      const field = find(...labels)
      return field && !field.shared && !field.status?.includes('待核对')
        && !major.crossFields?.some(span => span.fields.some(name => labels.some(label => name.endsWith(label)))) ? field : undefined
    }
    const raw = (...labels: string[]) => {
      const value = independent(...labels)?.raw
      return value == null ? null : String(value)
    }
    const includeSubjects = major.subjectYear === year
    const subjects = [major.subject, major.subjectName].filter(Boolean).join(' ')
    return {
      recordId: major.id,
      year,
      direction: '',
      collegeRaw: college,
      majorRaw: major.name,
      majorCode: major.code,
      cutoff: totalScore(independent('复试线')),
      entrantMean: totalScore(independent('进复单科及总分均分')),
      subjectMeans: independent('进复单科及总分均分')?.detail?.单科及总分 ?? null,
      subjectCutoffsRaw: raw('复试单科线'),
      admittedMean: totalScore(independent('拟录取均分', '均分', '录取均分')),
      admittedMin: totalScore(independent('录取最低分')),
      admittedMax: totalScore(independent('录取最高分')),
      entrantsRaw: raw('复试人数'),
      admittedRaw: raw('录取人数', '人数'),
      ratioRaw: raw('复录比'),
      planRaw: raw('计划招生人数'),
      actualAdmittedRaw: raw('统考实际录取人数') ?? (/调剂/.test(raw('录取人数', '人数') ?? '') ? raw('录取人数', '人数') : null),
      recommendedRaw: raw('拟推免人数'),
      recommendedKind: '拟推免',
      subjectsRaw: includeSubjects && subjects ? subjects : undefined,
      notes: [],
      raw: '',
      snapshotFields: fields,
      source: { title: '院校资料原有记录', sha256: '', pdfPages: [], printedPages: [], verification: '仅供参考，详情请核对官网' },
    }
  })
  const result = rows.map(row => ({ ...row }))
  const keys = ['cutoff', 'subjectCutoffsRaw', 'entrantMean', 'subjectMeans', 'admittedMean', 'admittedMin', 'admittedMax',
    'entrantsRaw', 'admittedRaw', 'ratioRaw', 'planRaw', 'recommendedRaw', 'actualAdmittedRaw'] as const
  for (const snapshot of snapshots) {
    const sameYear = result.filter(row => row.year === snapshot.year && row.recordId === major.id)
    if (!sameYear.length) {
      result.push(snapshot)
      continue
    }
    // 截图未区分方向/人群，不能补到专项、调剂或多个方向中的某一行。
    const row = sameYear.length === 1 ? sameYear[0] : undefined
    if (!row || row.direction || row.population || Object.keys(row.sharedFieldRefs ?? {}).length) continue
    const admissionKeys = ['entrantsRaw', 'admittedRaw', 'admittedMean', 'admittedMin', 'admittedMax'] as const
    const hasGroupConflict = admissionKeys.some(k => row[k] != null && snapshot[k] != null
      && String(row[k]).replace(/\s/g, '') !== String(snapshot[k]).replace(/\s/g, ''))
    const supplemented: string[] = []
    for (const key of keys) {
      if ((row[key] == null || row[key] === '') && snapshot[key] != null) {
        if (key === 'planRaw' && row.plan != null || key === 'recommendedRaw' && row.recommended != null) continue
        // 录取表与截图统计不一致时，不混合两组人数与分数。
        if (['entrantsRaw', 'admittedRaw', 'ratioRaw', 'admittedMean', 'admittedMin', 'admittedMax'].includes(key)
          && hasGroupConflict) continue
        Object.assign(row, { [key]: snapshot[key] })
        supplemented.push(key)
      }
    }
    if (supplemented.length) {
      row.snapshotFields = snapshot.snapshotFields
      row.notes = [...(row.notes ?? []), `历史截图补充字段：${supplemented.join('、')}`]
    }
  }
  return result.sort((left, right) => right.year - left.year)
}
