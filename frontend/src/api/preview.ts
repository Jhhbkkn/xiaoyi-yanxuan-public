import { demoSchoolPage, emptySupplement, schools, staticDemo } from './staticDemo'
import { ensureWorkspaceMeta } from '@/api/modules/workspace'
export interface PreviewField {
  raw: string | number | null; shared: string | null; status?: string
  detail?: { 单科及总分?: Record<string, number | null>; 总分数值?: number; originalRaw?: string | null; originalStatus?: string | null; adminCorrection?: { reason:string; sourceUrl:string; revision:number; updatedAt:string; status:string } }
}
export interface PreviewMajor { id: string; code: string | null; codeRaw?: string; name: string; degree?: string; publicSubject?: string; subject?: string; subjectName?: string; subjectBasis?: string; subjectYear?: number; subjectPending?: boolean; crossFields?: { fields: string[]; raw: string; description?: string }[]; fields: Record<string, PreviewField> }
export interface PreviewCollege { name: string; campus?: string; majors: PreviewMajor[] }
export interface PreviewSchool { name: string; province?: string; city?: string; is985: boolean; is211?: boolean; isDoubleFirstClass?: boolean; firstClassSubjects?: string[]; reviewNotes?: string[]; colleges: PreviewCollege[] }
let cached: Promise<PreviewSchool[]> | undefined
let cachedAt = 0
export function invalidatePreviewSchools() { cached = undefined; cachedAt = 0 }
export async function getPreviewSchools(): Promise<PreviewSchool[]> {
  if (staticDemo) return schools
  await ensureWorkspaceMeta()
  if (Date.now() - cachedAt > 30_000) cached = undefined
  if (!cached) { cachedAt = Date.now(); cached = fetch('/api/universities/source-records').then(async response => {
    if (!response.ok) throw new Error('数据加载失败')
    const body = await response.json() as { success: boolean; data?: PreviewSchool[] }
    if (!body.success || !Array.isArray(body.data)) throw new Error('数据加载失败')
    return body.data
  }).catch(error => { cached = undefined; throw error })
  }
  return cached
}

export interface SchoolSummary { name: string; province?: string; city?: string; is985: boolean; is211?: boolean; isDoubleFirstClass?: boolean; collegeCount: number; majorCount: number }
export interface SchoolPage { records: SchoolSummary[]; total: number; page: number; size: number; pages: number }
async function getData<T>(url: string): Promise<T> {
  const response = await fetch(url)
  if (!response.ok) throw new Error('数据加载失败')
  const body = await response.json() as { success: boolean; data?: T }
  if (!body.success || body.data == null) throw new Error('数据加载失败')
  return body.data
}
export function getSchoolPage(page: number, keyword: string, province: string, sort: string, category = ''): Promise<SchoolPage> {
  if (staticDemo) return Promise.resolve(demoSchoolPage(page, keyword, province, sort, category))
  const params = new URLSearchParams({ page: String(page), size: '8', keyword, province, sort, category })
  return getData<SchoolPage>(`/api/universities/source-records/page?${params}`)
}
export function getProvinces(): Promise<string[]> { return staticDemo ? Promise.resolve(['江苏', '浙江']) : getData<string[]>('/api/universities/source-records/provinces') }
export async function getPreviewSchool(name: string): Promise<PreviewSchool> {
  if (staticDemo) {
    const school = schools.find(item => item.name === name)
    if (!school) throw new Error('未找到演示院校')
    return school
  }
  await ensureWorkspaceMeta()
  return getData<PreviewSchool>(`/api/universities/source-records/${encodeURIComponent(name)}`)
}

export interface MajorOption { name: string; aliases: string[] }
export function getMajorOptions(): Promise<MajorOption[]> {
  if (staticDemo) return Promise.resolve([{ name: '计算机技术', aliases: ['085404'] }])
  return getData<MajorOption[]>('/api/universities/source-records/major-options')
}

export interface UserReview { message: string; issues?: { reason: string; pointer?: string }[] }
export interface SupplementSource { title: string; sha256: string; pdfPages: number[]; printedPages: number[]; verification: string }
export interface AnnualSupplement {
  structuredProvenance?: { formatVersion: number; kind: string; supplementedFields?: string[]; source?: Record<string, string | number> }
  userReview?: UserReview
  snapshotFields?: { label: string; field: PreviewField }[]
  officialFieldSources?: Record<string, {url: string; pdfPage?: number; scope?: string}>
  recordId: string; year: number; direction: string; directionRaw?: string | null; population?: string | null
  collegeRaw?: string | null; majorRaw?: string | null; majorCode?: string | null; degree?: string | null
  cutoff?: number | null; subjectCutoffs?: Record<string, number> | null; subjectCutoffsRaw?: string | null
  statusRaw?: string | null; plan?: number | null; planRaw?: string | null; recommended?: number | null
  recommendedRaw?: string | null; recommendedKind?: string | null; actualAdmittedRaw?: string | null; planScopeRaw?: string | null
  entrantsRaw?: string | null; admittedRaw?: string | null; ratioRaw?: string | null
  entrantMean?: number | null; subjectMeans?: Record<string, number | null> | null
  admissionBreakdown?: { firstChoiceRaw?: string | null; transferRaw?: string | null; totalRaw?: string | null; scope?: string; specialRaw?: string | null }
  admittedMax?: number | null; admittedMin?: number | null; admittedMean?: number | null; admittedMedian?: number | null
  sharedFieldRefs?: Record<string, string>; sharedScopes?: {id: string; raw: string}[]
  subjects?: {code: string; name: string}[] | null; subjectsRaw?: string; notes: string[]; raw: string; source: SupplementSource
}
export interface RetestSupplement {
  userReview?: UserReview
  college?: string | null; collegeRaw?: string | null; scopeRaw?: string | null; year?: number | null
  population?: string | null; form?: string | null; initialWeight?: number | null; retestWeight?: number | null
  retestPass?: number | null; retestPassRawPoints?: number | null; thresholdDetails?: string[]
  formula?: string | null; elimination?: string[] | null; raw: string; source: SupplementSource
  machine?: { system?: string | null; languages?: string[]; note?: string; ides?: string[]; compiler?: string | null
    editors?: string[]; dictionary?: string | null; practiceUrl?: string | null } | null
}
export interface PolicyAmount {
  amount?: number | null; amountMin?: number | null; amountMax?: number | null
  period?: string | null; studyYear?: number; populationRaw?: string | null; amountKind?: string | null
}
export interface FinanceSupplement {
  userReview?: UserReview
  visualTables?: {name: string; columns: string[]; rows: (string | number | null)[][]; notes?: string}[]
  key: string; year?: number | null; durationYears?: number | null; applicability?: string | null
  durationOptions?: {years?: number | null; yearsOptions: number[]; scopeRaw?: string | null}[]
  raw: string; source: SupplementSource
  tuition: (PolicyAmount & {scopeRaw?: string | null; recordIds?: string[]; status?: string; raw?: string; amountSchedule?: PolicyAmount[]})[]
  scholarships: (PolicyAmount & {name: string; coverage?: number | null; coverageKind?: string | null
    conditions?: string | null; raw?: string; amounts?: PolicyAmount[]})[]
}
export interface TransferAdmission {
  id: string; year: number | null; recordId?: string | null; raw: string; source: SupplementSource
  collegeRaw?: string | null; majorRaw?: string | null
  admittedRaw?: string | null; admittedMax?: number | null; admittedMin?: number | null; admittedMean?: number | null
  status: string
  displayOnly?: boolean; quotaRaw?: string | null; transferState?: 'none'; batchRaw?: string; statusNote?: string
  bindingStatus?: 'BOUND' | 'SOURCE_SCOPE' | 'UNRESOLVED'; sourceRecordId?: string
}
export interface SchoolSupplement { structured?: boolean; formatVersion?: number; transfers?: TransferAdmission[]; annual: AnnualSupplement[]; rules: RetestSupplement[]; finance: FinanceSupplement[] }
export function getSchoolSupplement(name: string, recordId?: string): Promise<SchoolSupplement> {
  if (staticDemo) return Promise.resolve(emptySupplement)
  const query = recordId ? `?${new URLSearchParams({recordId})}` : ''
  return getData<SchoolSupplement>(`/api/universities/source-records/${encodeURIComponent(name)}/supplement${query}`)
}
