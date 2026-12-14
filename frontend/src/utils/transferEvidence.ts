import type { TransferAdmission } from '@/api/preview'

export interface TransferDisplayRecord extends TransferAdmission {
  displayOnly?: boolean
  quotaRaw?: string | null
  transferState?: 'none'
  batchRaw?: string
  statusNote?: string
}

const numberPattern = '[0-9]+|[一二两三四五六七八九十百]+'
const majorPattern = /(?:\d{6}\s*)?(?:大数据技术与工程|计算机科学与技术|智能科学与技术|新一代电子信息技术|网络与信息安全|网络空间安全|电子科学与技术|计算机技术|计算机|软件工程|人工智能|通信工程|电子信息|数据科学|农业工程|控制工程)(?:\s*[（(][^（）()]{1,30}[）)])?\s*(?:学硕|专硕|学术型硕士|专业型硕士)?/g

function countValue(value: string): string | null {
  if (/^\d+$/.test(value)) return value
  const digits: Record<string, number> = { 一: 1, 二: 2, 两: 2, 三: 3, 四: 4, 五: 5, 六: 6, 七: 7, 八: 8, 九: 9 }
  if (value in digits) return String(digits[value])
  if (value === '十') return '10'
  const tens = /^([一二三四五六七八九])?十([一二三四五六七八九])?$/.exec(value)
  return tens ? String((tens[1] ? digits[tens[1]]! : 1) * 10 + (tens[2] ? digits[tens[2]]! : 0)) : null
}

function scopeFor(text: string, previous?: { college?: string; major?: string }) {
  const prefix = text.replace(/\s+/g, '').replace(/^\s*(?:20)?\d{2}\s*年\s*[：:]?\s*/, '')
  const college = /^(.*(?:学院|研究院|研究所|实验室|研究中心))/.exec(prefix)?.[1]?.trim()
  const candidates = [...prefix.matchAll(majorPattern)]
  const local = (college ? prefix.slice(college.length) : prefix).replace(/^[的：:]+/, '')
  const before = local.split(/调剂|招收调剂/)[0]?.replace(/第[一二三四五六七八九十\d]+批$/, '').trim() || ''
  const after = /(?:调剂录取|调剂招收|招收调剂)([^，,。；;\d]{2,40})/.exec(local)?.[1]
  const generic = before && !/[，,。；;和及、]|均有|其中|有[一二两三四五六七八九十百\d]+/.test(before) ? before : after
  const major = candidates.at(-1)?.[0]?.trim() || generic
  return { college: college || previous?.college, major: major || previous?.major }
}

function scoreValues(text: string) {
  const result: Pick<TransferAdmission, 'admittedMax' | 'admittedMin' | 'admittedMean'> = {}
  for (const [key, label] of [['admittedMax', '最高分'], ['admittedMin', '最低分'], ['admittedMean', '(?:平均分|均分)']] as const) {
    const matches = [...text.matchAll(new RegExp(`${label}\\s*(?:为|是|：|:)?\\s*(\\d+(?:\\.\\d+)?)`, 'g'))]
    if (matches.length === 1) {
      const value = Number(matches[0]![1])
      if (value >= 0 && value <= 500) result[key] = value
    }
  }
  return result
}

// 离线入库按原文范围提取数字，不为未匹配材料创建专业 ID，也不参与人数加总。
export function visualizeTransferEvidence(records: TransferAdmission[]): TransferDisplayRecord[] {
  let continuation: { source: string; college: string; majors: string[] } | undefined
  const result: TransferDisplayRecord[] = records.flatMap(record => {
    const sourceKey = JSON.stringify([record.year, record.source?.title, record.source?.pdfPages])
    const inherited = continuation
    continuation = undefined
    const explicit = scopeFor(record.raw)
    if (!record.recordId && !explicit.college && inherited?.source === sourceKey
      && explicit.major && inherited.majors.includes(explicit.major)) {
      record = { ...record, collegeRaw: inherited.college }
    }
    const namedMajors = [...new Set([...record.raw.replace(/\s+/g, '').matchAll(majorPattern)].map(match => match[0]))]
    if (!record.recordId && explicit.college && namedMajors.length > 1 && /均有调剂/.test(record.raw.replace(/\s+/g, ''))) {
      continuation = { source: sourceKey, college: explicit.college, majors: namedMajors }
    }
    if (record.recordId && [record.admittedRaw, record.admittedMin, record.admittedMax, record.admittedMean].some(value => value != null)) return [record]
    const clauses = record.raw.split(/[；;。]/).map(text => text.replace(/\s+/g, ' ').trim()).filter(Boolean)
    let previous: { college?: string; major?: string } | undefined
    return clauses.flatMap((clause, index): TransferDisplayRecord[] => {
      const scope = scopeFor(clause, previous)
      previous = scope
      const body = clause.replace(/\s+/g, '')
      const stateText = body.replace(/^(?:20)?\d{2}年[：:]?/, '')
      const none = /(?:^|[：:，,])(?:其余学院|其他学院|各学院|全校)?(?:均)?无调剂$/.test(stateText)
        || /^(?:其余学院|其他学院|各学院|全校)?(?:均)?(?:不接收|不招收)调剂$/.test(stateText)
      if (none) return [{ ...record, id: `${record.id}-${index}`, raw: clause, displayOnly: true,
        collegeRaw: /其余学院|其他学院/.exec(body)?.[0] || scope.college || '院校情况', majorRaw: '调剂情况', transferState: 'none' }]

      const quota = [...body.matchAll(new RegExp(`(?:有|共)?(${numberPattern})(?:个)?调剂名额|调剂名额(?:为|有|共|：|:)?(${numberPattern})(?:个|人)?`, 'g'))]
      const admitted = [...body.matchAll(new RegExp(`(?:调剂(?:录取|招收|招生|生源)?|招收调剂)(?:了|为|共)?([^，,。；;]{0,60}?)(${numberPattern})人`, 'g'))]
      // 多批次、多人数或专项混合的片段不压缩成一个统计值。
      const complex = /士兵|专项|\+\d|\d\+|退役/.test(body) || admitted.length > 1 || quota.length > 1
      const planned = /拟招|计划|预计|拟调剂/.test(body)
      const count = !complex && admitted.length === 1 ? countValue(admitted[0]![2]!) : null
      const places = !complex && quota.length === 1 ? countValue(quota[0]![1] || quota[0]![2]!) : null
      const values = !complex ? scoreValues(body) : {}
      const visual = count != null || places != null || Object.keys(values).length > 0
      if (!visual) return [{ ...record, id: `${record.id}-${index}`, raw: clause }]
      // 在“计算机和人工智能均有调剂，其中计算机录取21人”中，只标注有数字的最后一个专业。
      const marker = quota[0]?.index ?? admitted[0]?.index
      const prefix = marker == null ? clause : body.slice(0, marker + (admitted[0]?.[0]?.length ?? 0))
      const identity = scopeFor(prefix, scope)
      const lead = marker == null ? '' : body.slice(0, marker).split(/[，,：:]/).at(-1) || ''
      const combined = /(?:和|及|、)/.test(lead) && !/其中/.test(lead)
        ? lead.replace(/^.*(?:学院|研究院|研究所|实验室|研究中心)(?:的)?/, '').replace(/(?:均有|均|都|共|合计)$/, '') : null
      const batch = /第[一二三四五六七八九十\d]+批/.exec(clause)?.[0]
      return [{ ...record, ...values, id: `${record.id}-${index}`, raw: clause,
        admittedRaw: planned || admitted[0]?.[0]?.startsWith('调剂名额') ? null : count,
        quotaRaw: places ?? (planned ? count : null),
        collegeRaw: record.collegeRaw || identity.college || '学院未单列',
        majorRaw: record.majorRaw || combined || identity.major || '调剂情况',
        batchRaw: batch,
        displayOnly: !record.recordId,
      }]
    })
  })
  const yearsWithAdmissions = new Set(result.filter(row => row.admittedRaw != null && Number(row.admittedRaw) > 0).map(row => row.year))
  return result.map(row => row.transferState === 'none' && row.collegeRaw === '院校情况' && yearsWithAdmissions.has(row.year)
    ? { ...row, statusNote: '与同年录取人数记录不一致' } : row)
}

export function transferScoreRange(row: Pick<TransferAdmission, 'admittedMin' | 'admittedMax' | 'admittedMean'>) {
  const { admittedMin: min, admittedMax: max, admittedMean: mean } = row
  if (min == null || max == null || min < 0 || max > 500 || min > max || mean != null && (mean < min || mean > max)) return null
  const low = Math.max(0, Math.floor((min - 10) / 10) * 10)
  const high = Math.min(500, Math.ceil((max + 10) / 10) * 10)
  const position = (score: number) => 35 + (score - low) / (high - low) * 330
  return { min, max, mean, low, high, minX: position(min), maxX: position(max), meanX: mean == null ? null : position(mean) }
}
