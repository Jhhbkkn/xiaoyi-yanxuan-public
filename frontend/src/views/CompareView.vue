<script setup lang="ts">
import { staticDemo } from '@/api/staticDemo'
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowDown, ArrowUp, Bookmark, Bot, ChartColumnIncreasing, Check, ClipboardList, Cloud, Download, FileText, GraduationCap, Heart, Info, Layers3, MessageCircle, Plus, RefreshCw, Scale, Search, Send, ShieldCheck, Sparkles, TriangleAlert, Target, X } from '@lucide/vue'
import { Dialog, DialogContent, DialogDescription, DialogTitle } from '@/components/ui/dialog'
import { Sheet, SheetContent, SheetDescription, SheetHeader, SheetTitle } from '@/components/ui/sheet'
import WorkspaceImportReview from '@/components/WorkspaceImportReview.vue'
import FavoriteStatus from '@/components/FavoriteStatus.vue'
import ComparePicker from '@/features/comparison/ComparePicker.vue'
import XiaoyiAssistant from '@/components/XiaoyiAssistant.vue'
import { useAssistantStore, type AssistantMessage } from '@/stores/assistant'
import { answerQuestion, chartScore, comparisonRows, fieldNotes, insightsFor, refKey, resolveEntry, rowFieldKey, rowValue, warningsFor, type ComparisonEntry } from '@/features/comparison/data'
import { getPreviewSchool, getSchoolSupplement, type AnnualSupplement, type PreviewSchool, type SchoolSupplement } from '@/api/preview'
import { useComparisonStore, type ComparisonScheme } from '@/stores/comparison'
import { useGuestMigrationStore } from '@/stores/guestMigration'
import { useFavoritesStore } from '@/stores/favorites'
import { auth } from '@/stores/auth'
import { profileState } from '@/stores/profile'
import { normalizeForm, scoreTotal, targetTotal } from '@/features/recommendation/form'
import { currentHistory, evidenceRef, studyContext } from '@/features/assistant/context'
import type { AssistantPayload } from '@/api/modules/assistant'
const route = useRoute()
const router = useRouter()
const comparison = useComparisonStore()
const guestMigration = useGuestMigrationStore()
const favorites = useFavoritesStore()
const pickerOpen = ref(false)
const schemesOpen = ref(false)
const xiaoyi = ref<InstanceType<typeof XiaoyiAssistant>>()
const assistantStore = useAssistantStore()
const panelQuestion = ref('')
const messages = computed(() => assistantStore.sessions.comparison)
const saveOpen = ref(false)
const reportOpen = ref(false)
const schemeTitle = ref('')
const saveError = ref('')
const notice = ref('')
const entries = ref<ComparisonEntry[]>([])
const supplements = ref<Record<string, SchoolSupplement | null>>({})
const RECENT_YEARS = [2026, 2025, 2024] as const
const loading = ref(false)
const loadErrors = ref<string[]>([])
const activeTab = ref('overview')
const chartMetric = ref<'复试线' | '拟录取均分'>('复试线')
const cached = new Map<string, Promise<PreviewSchool>>()
const cachedSupplements = new Map<string, Promise<SchoolSupplement>>()
let generation = 0
let noticeTimer: ReturnType<typeof setTimeout> | undefined
watch(notice, value => {
  clearTimeout(noticeTimer)
  if (value) noticeTimer = setTimeout(() => { notice.value = '' }, 6000)
})
onBeforeUnmount(() => clearTimeout(noticeTimer))
const initialSchool = computed(() => typeof route.query.school === 'string' ? route.query.school : undefined)
const initialMajor = computed(() => typeof route.query.major === 'string' ? route.query.major : undefined)
const colors = ['#a15aca', '#638ade', '#d9a25c', '#65aa9d']
const tabs = [{ id: 'overview', label: '综合对比', icon: Layers3 }, { id: 'basic', label: '基础信息', icon: GraduationCap }, { id: 'subjects', label: '考试科目', icon: ClipboardList }, { id: 'admission', label: '招生与录取', icon: ChartColumnIncreasing }, { id: 'scope', label: '资料口径', icon: ShieldCheck }]
const overviewKeys = ['level', 'location', 'public', 'subject', 'cutoff', 'plan', 'ratio', 'mean']
const visibleRows = computed(() => activeTab.value === 'overview' ? overviewKeys.map(key => comparisonRows.find(row => row.key === key)!) : comparisonRows.filter(row => row.group === activeTab.value))
const warnings = computed(() => warningsFor(entries.value))
const insights = computed(() => insightsFor(entries.value))
const briefInsights = computed(() => {
  if (!entries.value.length) return []
  const subjects = [...new Set(entries.value.map(e => e.major.subject || '未提供'))]
  const publics = [...new Set(entries.value.map(e => e.major.publicSubject || '未提供'))]
  const scores = entries.value.map(e => chartScore(e, '复试线')).filter((v): v is number => v !== null)
  const years = [...new Set(entries.value.map(e => e.ref.dataYear))]
  const plans = [...new Set(entries.value.map(e => e.ref.planYear || '未标年份'))]
  const shared = entries.value.filter(e => e.ref.planYear && fieldNotes(e, `${String(e.ref.planYear).slice(-2)}拟招生人数`).length).length
  return [
    { title: '考试科目', text: `公共课组合原文：${publics.join('、')}；专业课代码：${subjects.join('、')}。含补记或待核对项时，请查看具体资料依据。` },
    { title: '分数参考', text: years.length === 1 && scores.length >= 2 ? `${years[0]} 年可比复试线为 ${Math.min(...scores)}–${Math.max(...scores)} 分，具体条目见左表。分数门槛不直接代表录取概率或整体竞争难度。` : '同年、口径明确的复试线不足两条，暂不做分数高低结论。' },
    { title: '招生计划', text: `现有计划标注为 ${plans.join('、')} 年${shared ? `，其中 ${shared} 条含共同或待核对口径` : ''}。请分别查看原始范围，拟招生人数不能等同于统考计划和实际录取人数。` },
  ]
})
const ready = computed(() => entries.value.length > 0 && entries.value.length === comparison.selected.length && !loading.value)
const dataYears = computed(() => [...new Set(entries.value.map(e => e.ref.dataYear))])
const sameYear = computed(() => dataYears.value.length === 1 && dataYears.value[0] !== null)
const chartEntries = computed(() => entries.value.map((entry, index) => ({ entry, color: colors[index]!, value: chartScore(entry, chartMetric.value) })))
const hasScores = computed(() => sameYear.value && chartEntries.value.filter(e => e.value !== null).length >= 2)
const draft = computed(() => {
  const id = auth.user?.id ?? 'guest'
  try { return normalizeForm(JSON.parse(sessionStorage.getItem(`xiaoyi-selection-draft-v1-${id}`) || '{}').form) } catch { return normalizeForm(null) }
})
const goalMajors = computed(() => draft.value.targetMajor.length ? draft.value.targetMajor : profileState.value?.targetMajor || [])
const goalRegions = computed(() => draft.value.targetRegion.length ? draft.value.targetRegion : profileState.value?.targetRegion || [])
const examYear = computed(() => draft.value.examYear || profileState.value?.examYear || '')
const mockScore = computed(() => scoreTotal(draft.value))
const regionInsight = computed(() => goalRegions.value.length ? entries.value.map(e => `${e.school.name}：${goalRegions.value.some(region => [e.school.province, e.school.city].includes(region)) ? '所在地区符合已填地区偏好' : '所在地区未命中已填偏好'}`).join('；') : '')
async function loadEntries() {
  const current = ++generation
  const refs = comparison.selected.map(e => ({ ...e }))
  loadErrors.value = []; entries.value = []; loading.value = refs.length > 0
  const results = await Promise.allSettled(refs.map(async item => {
    if (!cached.has(item.school)) cached.set(item.school, getPreviewSchool(item.school).catch(error => { cached.delete(item.school); throw error }))
    const school = await cached.get(item.school)!
    const result = resolveEntry(item, school)
    if (!result) throw new Error(`${item.school} · ${item.majorId} 的条目或年份已变化，请移除后重新选择。`)
    return result
  }))
  if (current !== generation) return
  const loadedEntries = results.filter((r): r is PromiseFulfilledResult<ComparisonEntry> => r.status === 'fulfilled').map(r => r.value)
  entries.value = loadedEntries
  loadErrors.value = results.flatMap((r, i) => r.status === 'rejected' ? [r.reason instanceof Error && r.reason.message.includes('年份已变化') ? r.reason.message : `${refs[i]!.school} · ${refs[i]!.majorId} 加载失败，请重试。`] : [])
  const supResults = await Promise.allSettled(loadedEntries.map(async entry => {
    const k = `${entry.school.name}\u0000${entry.major.id}`
    if (!cachedSupplements.has(k)) {
      cachedSupplements.set(k, getSchoolSupplement(entry.school.name, entry.major.id).catch(error => { cachedSupplements.delete(k); throw error }))
    }
    return [refKey(entry.ref), await cachedSupplements.get(k)!] as const
  }))
  if (current !== generation) return
  const nextSupplements: Record<string, SchoolSupplement | null> = {}
  for (const res of supResults) {
    if (res.status === 'fulfilled') nextSupplements[res.value[0]] = res.value[1]
  }
  supplements.value = nextSupplements
  loading.value = false
}
function recentSupplementRows(entry: ComparisonEntry, year: number): AnnualSupplement[] {
  const sup = supplements.value[refKey(entry.ref)]
  if (!sup) return []
  return sup.annual.filter(row => row.year === year)
}
function hasRecentSupplement(entry: ComparisonEntry): boolean {
  const sup = supplements.value[refKey(entry.ref)]
  return Boolean(sup?.annual.some(row => RECENT_YEARS.includes(row.year as 2024 | 2025 | 2026)))
}
function formatRecentYearSummary(entry: ComparisonEntry, year: number): string {
  const rows = recentSupplementRows(entry, year)
  if (!rows.length) return '暂无该年新版资料'
  return rows.map(row => {
    const scope = [row.directionRaw, row.population].filter(Boolean).join('·')
    const parts = [
      row.cutoff != null ? `复试线 ${row.cutoff}` : '',
      row.admittedMean != null ? `录均 ${row.admittedMean}` : (row.admittedMedian != null ? `录中位 ${row.admittedMedian}` : ''),
      row.admittedRaw ? `录取 ${row.admittedRaw}` : '',
      row.planRaw ? `计划 ${row.planRaw}` : '',
    ].filter(Boolean)
    const summary = parts.join(' / ') || row.statusRaw || '已收录（详见专业页）'
    return scope ? `${scope}：${summary}` : summary
  }).join('；')
}
watch(() => comparison.selected.map(refKey).join('|'), () => { void loadEntries() }, { immediate: true })
watch(() => auth.user?.id, () => { schemesOpen.value = false; saveOpen.value = false; reportOpen.value = false; pickerOpen.value = false; notice.value = ''; panelQuestion.value = ''; cached.clear(); cachedSupplements.clear() })
watch(() => route.query.add, value => { if (value === '1') pickerOpen.value = true }, { immediate: true })
watch(pickerOpen, open => { if (!open && route.query.add) void router.replace({ name: 'compare' }) })
function openPicker() { pickerOpen.value = true; notice.value = '' }
function addEntry(entry: ComparisonEntry) {
  cached.delete(entry.school.name)
  const error = comparison.add(entry.ref)
  if (error) { notice.value = error; return }
  pickerOpen.value = false; notice.value = `已加入 ${entry.school.name} · ${entry.major.id}。`
}
function rowYear(entry: ComparisonEntry, key: string) { return key === 'plan' ? entry.ref.planYear : entry.ref.dataYear }
function notesFor(entry: ComparisonEntry, row: typeof comparisonRows[number]) {
  const key = rowFieldKey(entry, row)
  return key ? fieldNotes(entry, key) : []
}
function favoriteEntry(entry: ComparisonEntry) { favorites.toggleMajor({ school: entry.school.name, id: entry.major.id, name: entry.major.name }) }
function isFavorite(entry: ComparisonEntry) { return favorites.majors.some(m => m.school === entry.school.name && m.id === entry.major.id) }
function openSave() { schemeTitle.value = `${entries.value.map(e => e.school.name).join(' / ')} 对比`.slice(0, 60); saveError.value = ''; saveOpen.value = true }
function saveScheme() {
  if (!schemeTitle.value.trim()) { saveError.value = '请填写方案名称。'; return }
  if (comparison.save(schemeTitle.value)) {
    saveOpen.value = false
    notice.value = auth.user ? '正在保存对比方案到账号…' : '对比方案已保存到当前浏览器，可在“我的方案”中继续查看。'
  } else saveError.value = comparison.storageNotice || comparison.error || '保存失败，请重试。'
}
function loadScheme(scheme: ComparisonScheme) {
  const unchanged = comparison.selected.map(refKey).join('|') === scheme.entries.map(refKey).join('|')
  cached.clear(); comparison.restore(scheme); schemesOpen.value = false
  if (unchanged) void loadEntries()
  notice.value = '已打开方案并重新读取资料。'
}
function retryEntries() { cached.clear(); cachedSupplements.clear(); void loadEntries() }
function formatDate(value: string) { return new Intl.DateTimeFormat('zh-CN', { dateStyle: 'medium', timeStyle: 'short', timeZone: 'Asia/Shanghai' }).format(new Date(value)) }
function conflictCloudText() {
  const cloud = comparison.conflict?.cloud
  if (!cloud) return ''
  const refs = 'selected' in cloud ? cloud.selected : cloud.entries
  return refs.map(ref => `${ref.school} · ${ref.college} · ${ref.majorId}（录取 ${ref.dataYear ?? '未标年份'} / 计划 ${ref.planYear ?? '未标年份'}）`).join('；')
}
function draftText() {
  return comparison.selected.map(ref => `${ref.school} · ${ref.college} · ${ref.majorId}（录取 ${ref.dataYear ?? '未标年份'} / 计划 ${ref.planYear ?? '未标年份'}）`).join('；')
}
const assistantContext = computed(() => entries.value.length ? entries.value.map(e=>`${e.school.name} · ${e.major.id}`).join(' / ') : '尚未选择对比条目')
const assistantKey = computed(() => JSON.stringify({ refs: entries.value.map(e => refKey(e.ref)),
  study: studyContext({ ...draft.value, examYear: /^20\d{2}$/.test(examYear.value) ? examYear.value : '', targetMajor: goalMajors.value, targetRegion: goalRegions.value }) }))
function requestComparison(question: string, history: AssistantMessage[]): AssistantPayload | null {
  if (loading.value || loadErrors.value.length) return null
  return { scope: 'comparison', step: 4, question, records: entries.value.map(evidenceRef),
    targetYear: /^20\d{2}$/.test(examYear.value) ? Number(examYear.value) : null,
    study: studyContext({ ...draft.value, examYear: /^20\d{2}$/.test(examYear.value) ? examYear.value : '', targetMajor: goalMajors.value, targetRegion: goalRegions.value }),
    history: currentHistory(history) }
}
function answerComparison(question: string, history: AssistantMessage[]): string {
  if (loading.value || loadErrors.value.length) return '当前对比资料尚未完整读取，请先等待加载完成或重试，暂不对缺失条目作结论。'
  if (/背景|适配|目标|偏好|适合/.test(question)) {
    return `你的本次考研年份：${examYear.value || '未填写'}；目标专业：${goalMajors.value.join('、') || '未填写'}；意向地区：${goalRegions.value.join('、') || '未填写'}。\n目标总分：${targetTotal(draft.value) ?? '未完整填写'}；模考总分：${mockScore.value ?? '未完整填写'}，两者分别记录。\n${regionInsight.value || '未填写地区偏好，暂不判断地区适配。'}\n${answerQuestion('资料有哪些需要核对',entries.value)}\n本科背景、目标分和自评不能直接转换为录取概率；学位、学习方式和报考资格需逐条核对。`
  }
  const record = entries.value.find(e=>question.includes(e.major.id))
  const named = entries.value.filter(e=>question.includes(e.school.name))
  const prior = [...history].reverse().find(m=>m.contextKey===assistantKey.value && entries.value.some(e=>m.question.includes(e.major.id)))
  const priorRecord = prior && /这所|这个|这条|它|为什么/.test(question) ? entries.value.find(e=>prior.question.includes(e.major.id)) : undefined
  return answerQuestion(question,record ? [record] : named.length ? named : priorRecord ? [priorRecord] : entries.value)
}
function followUp(question?: string) { xiaoyi.value?.open(question) }
function askPanel() { if (!assistantStore.busy && panelQuestion.value.trim()) { xiaoyi.value?.ask(panelQuestion.value); panelQuestion.value='' } }
function printReport() { window.print() }
const questions = ['与我的考研目标适配吗？','考试科目有何不同？', '复试线应该怎么看？', '有哪些资料需要核对？', '拟招生人数等于录取人数吗？']
</script>

<template>
  <div class="page-shell"><WorkspaceImportReview /></div>
  <div class="comparison-page">
    <div class="comparison-shell">
      <section class="comparison-hero" aria-labelledby="comparison-title"><img class="compare-introduction" src="/brand/reference-assets/characters/11-introducing.png" alt="" /><div class="comparison-hero-copy"><h1 id="comparison-title"><Scale />院校对比 <Sparkles :size="24" /></h1><p>把心仪院校放在一起，从考试科目、招生计划与复试数据出发，认真看清每一个选择的不同。</p><div class="hero-labels"><span><Check :size="14" />具体专业条目</span><span><Check :size="14" />真实资料对照</span><span><Check :size="14" />保留年份与口径</span></div></div></section>
      <section class="selection-bar" aria-label="管理对比对象"><div class="selection-label"><strong>对比条目</strong><span>{{ comparison.selected.length }} / 4 <Info :size="14" /></span></div><div class="selected-comparisons"><article v-for="(item,index) in comparison.selected" :key="refKey(item)" class="selected-comparison" :style="{ '--entry-color': colors[index] }"><span class="school-symbol"><GraduationCap :size="24" /></span><div><h2>{{ item.school }}</h2><p>{{ entries.find(e => refKey(e.ref) === refKey(item))?.major.name || item.majorId }}</p><small>{{ item.college }}{{ item.campus ? ` · ${item.campus}` : '' }}</small><small v-if="comparison.validationAt(index)" class="entry-stale">{{ comparison.staleReason(index) }}</small></div><div class="entry-order"><button type="button" :disabled="index === 0" aria-label="上移对比条目" @click="comparison.move(index, -1)"><ArrowUp :size="12" /></button><button type="button" :disabled="index === comparison.selected.length - 1" aria-label="下移对比条目" @click="comparison.move(index, 1)"><ArrowDown :size="12" /></button></div><button type="button" class="remove-comparison" :aria-label="`移除对比 ${item.school} ${item.majorId}`" @click="comparison.remove(item)"><X :size="14" /></button></article><button v-if="comparison.selected.length < 4" class="add-comparison" type="button" :disabled="comparison.selected.length >= 4" @click="openPicker"><span><Plus :size="20" />{{ comparison.selected.length >= 4 ? '已选满 4 条' : '添加院校' }}</span><small>从院校库选择具体专业</small></button></div><div class="selection-actions"><button class="compare-secondary" type="button" :disabled="!ready" @click="openSave"><Bookmark :size="17" />保存方案</button><button class="compare-primary" type="button" :disabled="!ready" @click="reportOpen = true"><Download :size="17" />导出报告</button></div></section>
      <div class="comparison-toolbar"><span>最多 4 个具体招生条目；同校不同学院、校区或专业可分别比较。</span><button v-if="comparison.signedIn" type="button" @click="guestMigration.manual()">迁移本机数据</button><button type="button" @click="schemesOpen = true"><Bookmark :size="14" />我的方案（{{ comparison.schemes.length }}）</button></div>
      <section v-if="!comparison.signedIn" class="comparison-sync is-local" aria-label="本机保存状态"><Info :size="14" /><span>未登录：对比仅保存在当前浏览器，登录后可迁移到账号。</span></section>
      <section v-else class="comparison-sync" :class="`is-${comparison.status}`" aria-live="polite"><Cloud :size="14" /><strong>{{ comparison.statusText }}</strong><span v-if="comparison.lastSyncedAt">最近同步：{{ formatDate(comparison.lastSyncedAt) }}</span><span v-if="comparison.status === 'error'">{{ comparison.error }}</span><button v-if="comparison.status === 'error'" type="button" @click="comparison.retry()"><RefreshCw :size="13" />重试</button></section>
      <section v-if="comparison.conflict && comparison.conflict.type !== 'DELETED'" class="comparison-conflict" role="status">
        <strong>{{ comparison.conflict.type === 'DATA_CHANGED' ? '当前对比有条目资料已变化' : '当前对比已在其他设备更新' }}</strong>
        <p v-if="comparison.conflict.type === 'DATA_CHANGED'">本机条目、年份与顺序已保留，不会自动替换。确认后才会按最新资料提交；如不再需要旧年份，请重新选择。</p>
        <p v-else>本机草稿与云端版本都已保留，自动保存已暂停。云端 revision {{ comparison.conflict.revision }}：{{ conflictCloudText() }}</p>
        <div class="conflict-actions">
          <template v-if="comparison.conflict.type === 'DATA_CHANGED'">
            <button type="button" class="compare-primary" @click="comparison.confirmStale()">确认使用最新资料</button>
            <button type="button" @click="comparison.reselect()">重新选择</button>
          </template>
          <template v-else>
            <button type="button" class="compare-primary" @click="comparison.useLocal()">使用本机</button>
            <button type="button" @click="comparison.useCloud()">使用云端</button>
            <button type="button" @click="comparison.reselect()">重新选择</button>
          </template>
        </div>
        <div v-if="comparison.conflict.reviewing" class="conflict-review"><p><strong>本机草稿：</strong>{{ draftText() || '尚未选择条目' }}</p><p v-if="conflictCloudText()"><strong>云端版本：</strong>{{ conflictCloudText() }}</p></div>
      </section>
      <p v-if="notice || comparison.notice" class="comparison-notice" role="status">{{ notice || comparison.notice }}</p><p v-if="comparison.storageNotice" class="comparison-notice" role="alert">{{ comparison.storageNotice }}</p>
      <div v-if="loadErrors.length" class="comparison-alert" role="alert"><p v-for="item in loadErrors" :key="item">{{ item }}</p><button type="button" @click="retryEntries">重试加载</button></div>
      <div class="comparison-layout"><section class="comparison-card comparison-main" aria-label="多维度数据对比"><nav class="comparison-tabs" aria-label="对比数据分类"><button v-for="tab in tabs" :key="tab.id" type="button" :aria-pressed="activeTab === tab.id" :class="{active:activeTab === tab.id}" @click="activeTab = tab.id"><component :is="tab.icon" :size="18" />{{ tab.label }}</button></nav>
        <div v-if="!comparison.selected.length" class="comparison-empty"><span class="empty-comparison-icon"><Scale :size="40" /></span><h2>把心仪院校放在一起看看</h2><p>从一所院校、一个具体专业开始，<br />让每一次比较都有清楚的依据。</p><button class="compare-primary" type="button" @click="openPicker"><Plus :size="17" />添加第一个对比条目</button><div class="empty-dimensions"><span><GraduationCap />基础信息</span><span><ClipboardList />考试科目</span><span><ChartColumnIncreasing />招生与录取</span><span><ShieldCheck />资料口径</span></div><p class="empty-caption">也可从院校详情或收藏夹中加入对比。</p></div>
        <div v-else-if="loading" class="comparison-loading" role="status">正在读取所选条目的最新资料…</div>
        <template v-else-if="entries.length"><div class="comparison-section-heading"><h2><Layers3 :size="21" />{{ tabs.find(t => t.id === activeTab)?.label }}<span>按具体专业与方向原文对照</span></h2><small>{{ entries.length }} 个已加载条目</small></div>
          <div class="comparison-table-scroll" role="region" aria-label="招生条目对比表，可横向滚动" tabindex="0"><table class="comparison-table"><caption class="sr-only">{{ tabs.find(t => t.id === activeTab)?.label }}，院校作为列，对比项目作为行</caption><thead><tr><th scope="col">对比项目</th><th v-for="(entry,index) in entries" :key="refKey(entry.ref)" scope="col" :style="{ '--entry-color': colors[index] }"><strong>{{ entry.school.name }}</strong><small>{{ entry.college.name }}{{ entry.college.campus ? ` · ${entry.college.campus}` : '' }}</small><small>{{ entry.major.name }} · {{ entry.major.id }}</small></th></tr></thead><tbody><tr v-for="row in visibleRows" :key="row.key"><th scope="row">{{ row.label }}<small v-if="row.field">{{ row.key === 'plan' ? '拟招生计划年份单独标注' : '对应录取数据年份' }}</small></th><td v-for="entry in entries" :key="refKey(entry.ref)"><span :class="{ 'score-value': row.score }">{{ rowValue(entry,row) }}</span><small v-if="row.field && rowYear(entry,row.key)" class="cell-year">{{ rowYear(entry,row.key) }} 年</small><small v-for="note in notesFor(entry,row)" :key="note" class="cell-note">{{ note }}</small></td></tr></tbody></table></div>
          <div v-if="activeTab === 'scope'" class="scope-explanation"><h3><ShieldCheck :size="18" />每个条目都可以核对原文</h3><p>来源为小怡研选已收录的院校资料。数据按记录 ID 定位，空白、斜杠、零值和共同口径分别保留，不补造缺失字段。</p><div v-for="entry in entries" :key="refKey(entry.ref)" class="source-entry"><strong>{{ entry.school.name }} · {{ entry.major.id }}</strong><p>{{ entry.major.subjectBasis || '专业课依据未单列' }}</p><p v-for="span in entry.major.crossFields || []" :key="span.fields.join()">跨列原文 {{ span.raw }}（{{ span.fields.join('、') }}）：{{ span.description || '字段归属待核对' }}</p><div><RouterLink :to="{ name:'school-detail',params:{id:entry.school.name},query:{major:entry.major.id} }">核对专业详情</RouterLink><a :href="`/api/universities/source-records/${encodeURIComponent(entry.school.name)}`" target="_blank" rel="noopener">查看资料接口原文</a></div></div></div>
          <section v-if="activeTab === 'overview' || activeTab === 'admission'" class="score-comparison" aria-label="近三年新版招生资料对照"><div class="comparison-section-heading"><h2><ChartColumnIncreasing :size="21" />近三年（2024—2026）新版资料对照</h2></div><p class="comparison-caption">优先展示新版近三年资料，缺失年份显示缺失，不用旧截图字段补齐；2027 年拟招计划在上方“拟招生人数”行单列展示。</p><div class="comparison-table-scroll" tabindex="0"><table class="comparison-table"><thead><tr><th scope="col">招生年度</th><th v-for="entry in entries" :key="refKey(entry.ref)" scope="col">{{ entry.school.name }}<small>{{ entry.major.id }} · {{ hasRecentSupplement(entry) ? '已有近三年新版资料' : '暂无近三年资料' }}</small></th></tr></thead><tbody><tr v-for="year in RECENT_YEARS" :key="year"><th scope="row">{{ year }} 年</th><td v-for="entry in entries" :key="refKey(entry.ref)">{{ formatRecentYearSummary(entry, year) }}</td></tr></tbody></table></div></section>
          <section v-if="activeTab === 'overview' || activeTab === 'admission'" class="score-comparison"><div class="comparison-section-heading"><h2><ChartColumnIncreasing :size="21" />{{ sameYear ? dataYears[0] : '对应年份' }} 年分数对照</h2><select v-model="chartMetric" aria-label="选择分数对照指标"><option>复试线</option><option>拟录取均分</option></select></div><p class="comparison-caption">只对照同年、口径明确的总分。缺失、共同值、待核对与跨列不明的分数不绘图。</p><div v-if="hasScores" class="score-chart"><div v-for="item in chartEntries" :key="refKey(item.entry.ref)" class="chart-row"><div><strong>{{ item.entry.school.name }}</strong><small>{{ item.entry.major.id }}</small></div><div class="chart-track"><span v-if="item.value !== null" :style="{width:`${Math.min(100, Math.max(0, item.value / 500 * 100))}%`,background:item.color}" /></div><span>{{ item.value === null ? '暂无可比值' : `${item.value} 分` }}</span></div><div class="chart-axis"><span>0</span><span>250</span><span>500 分</span></div></div><p v-else class="chart-empty">同年、口径明确的有效分数不足两条，暂不绘图。</p><p class="comparison-footnote">当前图示仅供同口径单年对照；复试线不代表录取概率，分数高低不能直接等同于整体竞争难度。</p></section>
          <details v-if="warnings.length" class="comparison-scope-warnings"><summary><TriangleAlert :size="17" />口径与风险提醒（{{ warnings.length }} 项）</summary><ul><li v-for="warning in warnings" :key="warning">{{ warning }}</li></ul></details><div class="compare-bottom-actions"><div v-for="entry in entries" :key="refKey(entry.ref)"><button type="button" :aria-pressed="isFavorite(entry)" :disabled="favorites.busy" @click="favoriteEntry(entry)"><Heart :size="15" :fill="isFavorite(entry) ? 'currentColor' : 'none'" />{{ isFavorite(entry) ? '已收藏' : '收藏' }} {{ entry.school.name }} · {{ entry.major.id }}</button><RouterLink :to="{ name:'school-detail',params:{id:entry.school.name},query:{major:entry.major.id} }">院校详情</RouterLink></div></div>
        </template>
      </section>
      <aside class="comparison-card comparison-analysis" aria-label="小怡对比分析"><h2><Bot />对比解读 · 小怡</h2><p class="analysis-intro">把不同之处看清楚，选择才更有底气。<br />我会根据当前条目的原始资料，帮你梳理值得关注的信息。</p><span class="analysis-method">{{ assistantStore.status?.ready ? '资料摘要 + DeepSeek 追问解读' : '当前提供基于资料的规则解读' }}</span><div v-if="!entries.length" class="analysis-awaiting"><Search :size="28" /><p>添加院校后，一起看看<br />考试科目、分数与招生口径的差异。</p></div><template v-else><div v-if="goalMajors.length || goalRegions.length || examYear" class="comparison-goal"><h3><Target :size="16" />你的本次目标</h3><p v-if="examYear">{{ examYear }} 年考研</p><p v-if="goalMajors.length">专业：{{ goalMajors.join('、') }}</p><p v-if="goalRegions.length">地区：{{ goalRegions.join('、') }}</p><p v-if="mockScore !== null">本次模考总分：{{ mockScore }} 分（不作为目标分）</p></div><div class="insight-list"><article v-for="(insight,index) in briefInsights" :key="insight.title"><component :is="[ClipboardList,ChartColumnIncreasing,Layers3,ShieldCheck][index]" /><div><h3>{{ insight.title }}</h3><p>{{ insight.text }}</p><button class="insight-followup" type="button" @click="followUp(`${insight.title}有哪些依据和风险？`)">追问这一项</button></div></article></div><div v-if="regionInsight" class="analysis-goal-note"><h3>地区偏好对照</h3><p>{{ regionInsight }}</p></div><div class="analysis-advice"><h3><Sparkles :size="18" />小怡的建议</h3><p>先确认考试科目和报考条件，再对照同年分数与招生口径。共同计划、零值和待核对项请进一步查阅公告。</p><p>资料不足时，我不会给出录取概率或冲稳保承诺。</p></div></template><p class="analysis-footer">{{ staticDemo ? '演示站提供基于虚构资料的规则解读。' : '资料摘要按原始数据整理；点击追问可调用 DeepSeek。缺少历史资料时不分析年度涨跌。' }}</p><section class="analysis-shared-chat" aria-label="与小怡的共同对话"><h3><MessageCircle :size="17" />继续和小怡聊聊 <span>{{ messages.length }} 条对话</span></h3><p class="shared-chat-note">这里与悬浮小怡共用上下文和全部记录。AI 提问时会将当前条目、必要学习信息及相关对话发送至 DeepSeek。</p><article v-for="message in messages.slice(-2)" :key="message.id"><small>{{ message.contextKey === assistantKey ? '当前对比' : '此前对比条件' }}</small><strong>{{ message.question }}</strong><small>{{ message.mode === 'ai' ? 'DeepSeek' : '规则解读' }}{{ message.state === 'error' ? ' · 请求未完成' : '' }}</small><p>{{ message.state === 'pending' ? '正在结合当前条目分析，请稍候…' : message.answer }}</p></article><p v-if="assistantStore.busy" role="status">小怡正在分析，请等待当前回答完成。</p><div class="analysis-quick-questions"><button v-for="question in questions.slice(0,2)" :key="question" type="button" :disabled="assistantStore.busy" @click="followUp(question)">{{ question }}</button></div><form class="analysis-chat-form" @submit.prevent="askPanel"><label class="sr-only" for="comparison-panel-question">向小怡提问（右侧分析）</label><input id="comparison-panel-question" v-model="panelQuestion" maxlength="500" :disabled="assistantStore.busy" placeholder="问问某个对比项目…" /><button type="submit" aria-label="发送右侧提问" :disabled="assistantStore.busy || !panelQuestion.trim()"><Send :size="17" /></button></form><button type="button" class="analysis-open-chat" @click="followUp()">展开完整对话与记录</button></section></aside></div>
      <FavoriteStatus />
      <p class="comparison-local-note"><Info :size="14" />{{ comparison.signedIn ? '对比条目添加、移除或调整顺序后自动保存到账号；命名方案需手动保存。同步失败或冲突时不会显示为已保存。' : '未登录：对比条目和命名方案仅保存在当前浏览器；登录后可把当前账号后缀的本机数据迁移到账号。' }}</p>
    </div>

    <ComparePicker v-model="pickerOpen" :selected="comparison.selected" :initial-school="initialSchool" :initial-major="initialMajor" @add="addEntry" />
    <XiaoyiAssistant ref="xiaoyi" scope="comparison" title="小怡对比助手" :context="assistantContext" :context-key="assistantKey" welcome="嗨，我是小怡～有什么想聊的直接发我就好，还没加对比学校也可以先随便聊聊。" :suggestions="questions" :answer="answerComparison" :request="requestComparison" bubble="想进一步看懂院校差异吗？" anchor=".comparison-analysis" />
    <Sheet v-model:open="schemesOpen"><SheetContent class="comparison-drawer"><SheetHeader><SheetTitle>我的对比方案</SheetTitle><SheetDescription>{{ comparison.signedIn ? '方案随账号保存；打开时重新读取院校资料，不沿用过期数据。' : '未登录时方案仅保存在当前浏览器；打开时重新读取院校资料。' }}</SheetDescription></SheetHeader><div class="picker-body"><p v-if="!comparison.schemes.length" class="picker-state">还没有保存方案。选择条目后，点击“保存方案”即可留存本次比较。</p><article v-for="scheme in comparison.schemes" :key="scheme.id" class="saved-comparison"><h3>{{ scheme.title }}</h3><small>{{ formatDate(scheme.createdAt) }}<template v-if="scheme.pending"> · 正在保存到账号…</template></small><small v-if="scheme.stale" class="entry-stale">条目资料已变化，打开后需确认</small><small v-if="scheme.error" class="entry-stale">{{ scheme.error }}</small><p v-for="entry in scheme.entries" :key="refKey(entry)">{{ entry.school }} · {{ entry.college }} · {{ entry.majorId }}</p><div v-if="comparison.schemeConflicts[scheme.id]" class="scheme-conflict"><p v-if="comparison.schemeConflicts[scheme.id].type === 'DELETED'">账号中已删除该方案，本机草稿仍保留。</p><p v-else>账号中已有不同内容（revision {{ comparison.schemeConflicts[scheme.id].revision }}），请选择保留方式。</p><div class="conflict-actions"><template v-if="comparison.schemeConflicts[scheme.id].type === 'DELETED'"><button type="button" @click="comparison.viewDeletedScheme(scheme.id)">查看云端删除状态</button><button type="button" @click="comparison.saveAsNewScheme(scheme.id)">另存为新方案</button><button type="button" @click="comparison.ignoreDeletedScheme(scheme.id)">忽略</button></template><template v-else><button type="button" @click="comparison.useLocalScheme(scheme.id)">使用本机</button><button type="button" @click="comparison.useCloudScheme(scheme.id)">使用云端</button><button type="button" @click="comparison.reselectScheme(scheme.id)">重新选择</button></template></div></div><div><button v-if="scheme.error && !scheme.pending" class="compare-secondary" type="button" @click="comparison.retryScheme(scheme.id)">重试保存</button><button class="compare-primary" type="button" @click="loadScheme(scheme)">打开方案</button><button class="compare-secondary" type="button" @click="comparison.deleteScheme(scheme.id)">删除</button></div></article></div></SheetContent></Sheet>
    <Dialog v-model:open="saveOpen"><DialogContent class="comparison-dialog"><DialogTitle>保存对比方案</DialogTitle><DialogDescription>保存当前具体招生条目的选择；登录后保存到账号，未登录仅保存在本浏览器。</DialogDescription><label class="scheme-name" for="comparison-scheme-name">方案名称<input id="comparison-scheme-name" v-model="schemeTitle" maxlength="60" /></label><p class="comparison-caption">{{ auth.user ? '保存到当前账号，可在其他设备打开。' : '未登录时仅保存在当前浏览器，登录后可迁移到账号。' }}</p><p v-if="saveError" class="comparison-error" role="alert">{{ saveError }}</p><div class="dialog-actions"><button class="compare-secondary" type="button" @click="saveOpen = false">取消</button><button class="compare-primary" type="button" @click="saveScheme">保存方案</button></div></DialogContent></Dialog>
    <Dialog v-model:open="reportOpen"><DialogContent class="comparison-dialog report-preview"><DialogTitle>导出对比报告</DialogTitle><DialogDescription>报告包含当前 {{ entries.length }} 个具体条目的完整对比、年份、资料口径与解读。点击下方按钮，在浏览器打印窗口中选择“另存为 PDF”。</DialogDescription><div class="report-summary"><FileText :size="32" /><div><strong>小怡研选 · 院校对比报告</strong><p>{{ entries.map(e => e.school.name).join(' / ') }}</p><small>各年份单独标注，包含缺失项与共同口径说明。</small></div></div><div class="dialog-actions"><button class="compare-secondary" type="button" @click="reportOpen = false">返回对比</button><button class="compare-primary" type="button" @click="printReport"><Download :size="17" />打印／另存为 PDF</button></div></DialogContent></Dialog>
    <section class="comparison-print-report"><h1>小怡研选 · 院校对比报告</h1><p>生成时间：{{ formatDate(new Date().toISOString()) }} · 数据来源：小怡研选院校资料库</p><p>对比对象为具体学院／校区和专业条目；录取数据与拟招生计划年份分开标注。数据仅供参考，请核对院校公告。</p><table><thead><tr><th>对比项目</th><th v-for="entry in entries" :key="refKey(entry.ref)">{{ entry.school.name }}<br />{{ entry.college.name }}<br />{{ entry.major.name }} · {{ entry.major.id }}</th></tr></thead><tbody><tr v-for="row in comparisonRows" :key="row.key"><th>{{ row.label }}</th><td v-for="entry in entries" :key="refKey(entry.ref)">{{ rowValue(entry,row) }}<template v-if="row.field && rowYear(entry,row.key)">（{{ rowYear(entry,row.key) }} 年）</template><p v-for="note in notesFor(entry,row)" :key="note">{{ note }}</p></td></tr></tbody></table><h2>对比解读</h2><p v-for="insight in insights" :key="insight.title"><strong>{{ insight.title }}：</strong>{{ insight.text }}</p><h2 v-if="warnings.length">口径与风险提醒</h2><ul><li v-for="warning in warnings" :key="warning">{{ warning }}</li></ul><p>当前为基于原始资料的规则解读，不代表录取概率；缺少历史数据时不提供趋势判断。</p></section>
  </div>
</template>
<style scoped src="@/features/comparison/comparison.css"></style>

<style src="@/features/comparison/drawer.css"></style>
