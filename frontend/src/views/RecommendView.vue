<script setup lang="ts">
import { staticDemo } from '@/api/staticDemo'
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { BookOpen, Bot, ChartColumnIncreasing, Check, CircleHelp, Clock3, GraduationCap, Layers3, Lightbulb, RotateCcw, ShieldCheck, SlidersHorizontal, Sparkles, Target, UserRound } from '@lucide/vue'
import ProfileChoices from '@/components/ProfileChoices.vue'
import XiaoyiAssistant from '@/components/XiaoyiAssistant.vue'
import { Sheet, SheetContent, SheetDescription, SheetHeader, SheetTitle } from '@/components/ui/sheet'
import { useGuestMigrationStore } from '@/stores/guestMigration'
import { useSelectionSchemesStore, type SavedSelectionScheme } from '@/stores/selectionSchemes'
import SelectionResults from '@/features/recommendation/SelectionResults.vue'
import { assessmentQuestion, createPlan, selectionAnswer, sortCandidates, type SelectionPlan } from '@/features/recommendation/plan'
import { loadPlanEvidence } from '@/features/recommendation/evidence'
import { buildShortlist } from '@/features/recommendation/shortlist'
import type { AssistantMessage } from '@/stores/assistant'
import { selectionPayload } from '@/features/assistant/context'
import type { AssistantPayload } from '@/api/modules/assistant'
import { getMajorOptions, getSchoolPage, getPreviewSchools, type MajorOption } from '@/api/preview'
import { auth } from '@/stores/auth'
import { loadProfile, profileState } from '@/stores/profile'
import { blankForm, educationTypes, normalizeForm, preparationSubjects, priorities, regions, schoolTiers, scoreRows, scoreTotal, targetTotal, selfAssessments, validateStep } from '@/features/recommendation/form'

const savedSchemes = useSelectionSchemesStore()
const migration = useGuestMigrationStore()
const savedSchemesOpen=ref(false)
const route=useRoute()
const currentYear = Number(new Intl.DateTimeFormat('en', { year: 'numeric', timeZone: 'Asia/Shanghai' }).format(new Date()))
const years = Array.from({ length: 6 }, (_, i) => String(currentYear + i))
const form = reactive(blankForm())
const step = ref(1)
const useProfile = ref(true)
const notice = ref('')
const error = ref('')
const plan = ref<SelectionPlan | null>(null)
const generating = ref(false)
const generationError = ref('')
let planGeneration = 0
const xiaoyi = ref<InstanceType<typeof XiaoyiAssistant>>()
const formHeading = ref<HTMLElement>()
const schoolPicker = ref<InstanceType<typeof ProfileChoices>>()
const majorPicker = ref<InstanceType<typeof ProfileChoices>>()
const undergraduatePicker = ref<InstanceType<typeof ProfileChoices>>()
const undergraduateMajor = computed({ get: () => form.major ? [form.major] : [], set: (values: string[]) => { form.major = values[0] || '' } })
const graduationYears = computed(() => [...new Set([form.graduation, ...Array.from({ length: currentYear + 11 - 1900 }, (_, i) => String(currentYear + 10 - i))])].filter(Boolean))
const majorOptions = ref<MajorOption[]>([])
const majorsLoading = ref(false)
const majorsError = ref('')
const majorNames = computed(() => majorOptions.value.map(option => option.name))
const majorAliases = computed(() => Object.fromEntries(majorOptions.value.map(option => [option.name, option.aliases])))
const labels = ['完善基本信息', '设定考研目标', '学习情况评估', '生成择校方案']
const heroes = [
  { title: '智能择校', description: '从你的背景、目标与学习情况出发，一起找到更适合的院校与专业。', bubble: '告诉我你的情况和目标，\n一起规划你的择校方向吧！', image: '02-writing-book.png', features: [{ icon: Target, title: '个性化匹配', text: '结合背景与择校偏好' }, { icon: ChartColumnIncreasing, title: '数据有依据', text: '仅使用已有年份资料' }, { icon: SlidersHorizontal, title: '条件可调整', text: '按当前需求灵活修改' }] },
  { title: '智能择校 · 设定考研目标', description: '明确报考方向与择校偏好，让每一次筛选都更贴近你的目标。', bubble: '把你的考研目标告诉我吧～\n理想的方向，我们一起找！', image: '03-using-laptop.png', features: [{ icon: Target, title: '目标聚焦', text: '明确报考方向与范围' }, { icon: SlidersHorizontal, title: '灵活调整', text: '本次选择可随时修改' }, { icon: Layers3, title: '偏好清晰', text: '记录你更在意的条件' }] },
  { title: '智能择校 · 学习情况评估', description: '了解当前基础、复习进度与备考状态，为后续分析补充更完整的信息。', bubble: '', image: '', features: [{ icon: ChartColumnIncreasing, title: '了解当前水平', text: '梳理各科基础与成绩' }, { icon: Layers3, title: '记录复习进度', text: '找到下一阶段的重点' }, { icon: Target, title: '明确备考方向', text: '为后续择校分析做准备' }] },
  { title: '智能择校 · 生成择校方案', description: '将你的目标与已有院校资料放在一起，查看候选条目、入选依据和需要核对的风险。', bubble: '想深入了解方案？\n可以继续向我追问哦～', image: '10-laptop-and-books.png', features: [{ icon: Layers3, title: '真实资料', text: '保留具体条目和年份' }, { icon: ShieldCheck, title: '解释与风险', text: '逐项了解入选依据' }, { icon: Bot, title: '继续追问', text: '承接当前方案交流' }] },
]
const hero = computed(() => heroes[step.value - 1]!)
const assistant = computed(() => step.value === 1 ? {
  intro: '你好呀，我是小怡。还没想好考什么学校、怎么准备，或者填写时有疑问，都可以直接和我聊，不用等填完表。',
  items: [{ icon: GraduationCap, title: '个人背景', text: '了解你的教育经历与专业方向。' }, { icon: ChartColumnIncreasing, title: '英语背景', text: '记录四六级情况，四级和六级成绩均选填。' }, { icon: Target, title: '本次目标', text: '目标专业与地区，可在下一步继续调整。' }],
} : step.value === 2 ? {
  intro: '想去哪里，想学什么，你更看重什么？把目标和偏好告诉我，我们先把择校方向梳理清楚。',
  items: [{ icon: GraduationCap, title: '院校层次', text: '可同时选择多个层次，保留更多探索空间。' }, { icon: Layers3, title: '考试科目偏好', text: '记录 408 或自命题偏好，后续结合资料筛选。' }, { icon: Target, title: '择校侧重点', text: '这些是你的个人偏好；缺少依据的维度不会随意评分。' }],
} : step.value === 3 ? {
  intro: '每个人都有自己的复习节奏。成绩不是唯一的参考，也不用为了填写而猜分，暂无成绩可以直接跳过。',
  items: [{ icon: BookOpen, title: '成绩信息', text: '填写同一次模考或自测成绩，仅完整填写后计算总分。' }, { icon: Layers3, title: '复习进度', text: '按各科实际进度填写，暂未开始也没关系。' }, { icon: Clock3, title: '学习时长', text: '记录平均每日投入，帮助梳理备考安排。' }, { icon: UserRound, title: '自我评估', text: '补充当前状态，让后续建议更贴近你的实际情况。' }],
} : {
  intro: '候选方案是进一步了解学校的起点。点击向小怡追问，我会承接你的背景、考研目标与当前方案，继续解释依据和风险。',
  items: [{ icon: Layers3, title: '具体招生条目', text: '同校不同学院和专业分别展示，年份与口径单列。' }, { icon: ShieldCheck, title: '有依据的解读', text: '读取已有各年度资料，明确标注缺失年份和字段。' }, { icon: Bot, title: '方案后继续聊', text: '点击条目中的追问入口，了解为什么入选、需要注意什么。' }],
})
const assistantContext = computed(() => `第 ${step.value} 步 · ${labels[step.value-1]}${plan.value ? ` · 综合短名单 ${buildShortlist(plan.value.candidates).综合候选.length} 所` : ''}`)
const assistantKey = computed(() => `${step.value}|${plan.value?.id || JSON.stringify(form)}`)
const assistantQuestions = computed(() => step.value === 1 ? ['我还没想好考什么学校','学历和教育类型怎么填？','四六级分数必须填写吗？'] : step.value === 2 ? ['帮我梳理一下择校方向','408 和自命题偏好怎么选？'] : step.value === 3 ? ['我有点焦虑，怎么开始复习？','目标分和模考分有什么区别？','怎么安排复习？'] : ['这份方案怎么划分冲稳保？','有哪些风险需要核对？','接下来怎么备考？'])
function answerSelection(question: string, history: AssistantMessage[]) { return selectionAnswer(question, form, step.value, plan.value, history) }
function requestSelection(question: string, history: AssistantMessage[]): AssistantPayload | null {
  const current = step.value === 4 && !generating.value ? plan.value : null
  const candidates = current?.candidates ?? []
  if (current && assessmentQuestion.test(question)) return null
  const overview = buildShortlist(candidates).综合候选
  const first = new Set(overview)
  const ordered = [...overview, ...candidates.filter(candidate=>!first.has(candidate))]
  const payload = selectionPayload(form, step.value, ordered.map(candidate => candidate.entry), question, history)
  payload.confirmedYears = Object.fromEntries(payload.records.flatMap(record => {
    const years = candidates.find(candidate => candidate.entry.major.id === record.recordId)?.confirmedYears
    return years?.length ? [[record.recordId, years]] : []
  }))
  return payload
}
function followUp(question?: string) { xiaoyi.value?.open(question) }
const rows = computed(() => scoreRows(form))
const total = computed(() => scoreTotal(form))
const draftKey = () => `xiaoyi-selection-draft-v1-${auth.user?.id ?? 'guest'}`
let restoredDraft = false
let appliedProfile = false
let hydrating = false
function restoreDraft() {
  hydrating = true
  Object.assign(form, blankForm())
  step.value = 1; notice.value = ''; error.value = ''; plan.value = null; generating.value = false; generationError.value = ''; ++planGeneration
  restoredDraft = false; appliedProfile = false; useProfile.value = true
  try {
    const raw = sessionStorage.getItem(draftKey())
    if (raw) {
      const draft = JSON.parse(raw)
      Object.assign(form, normalizeForm(draft.form))
      useProfile.value = draft.useProfile !== false
      // Reopen from the beginning so changed or incomplete conditions can be reviewed.
      restoredDraft = true
      notice.value = '已恢复本次填写，你可以继续检查和调整。'
    }
  } catch { notice.value = '上次填写未能恢复，请重新填写。' }
  hydrating = false
}
function applyProfile() {
  const p = profileState.value
  if (!p || !useProfile.value || appliedProfile || restoredDraft) return
  const defaults = { school: p.school ? [p.school] : [], major: p.major, educationType: p.educationType || '', degree: p.degree, graduation: p.graduation, examYear: p.examYear === '暂未确定' ? '' : p.examYear, applyType: p.applyType, studyMode: p.studyMode, targetMajor: [...p.targetMajor], targetRegion: [...p.targetRegion], targetSchool: [...p.targetSchool] }
  for (const [key, value] of Object.entries(defaults)) {
    const field = key as keyof typeof defaults
    if (!form[field].length) Object.assign(form, { [field]: value })
  }
  appliedProfile = true
  notice.value = '已带入个人中心已有资料；本次修改不会覆盖长期目标。'
}
watch(() => auth.user?.id, () => { savedSchemesOpen.value=false; restoreDraft(); applyProfile() }, { immediate: true, flush: 'sync' })
watch(()=>route.query.schemes,value=>{if(value==='1')savedSchemesOpen.value=true},{immediate:true})
watch(() => profileState.value, applyProfile)
watch(useProfile, enabled => { if (enabled) applyProfile() })
watch(form, () => { error.value = ''; plan.value = null; ++planGeneration; generating.value = false }, { deep: true, flush: 'sync' })
watch(() => form.english, level => {
  if (level !== '通过四级' && level !== '通过六级') form.cet4Score = ''
  if (level !== '通过六级') form.cet6Score = ''
})
watch([form, useProfile], () => {
  if (hydrating) return
  try { sessionStorage.setItem(draftKey(), JSON.stringify({ form, useProfile: useProfile.value })) }
  catch { notice.value = '浏览器暂时无法保留填写内容，请保持当前页面打开。' }
}, { deep: true, flush: 'sync' })
async function searchSchools(query: string) { return (await getSchoolPage(1, query, '', 'name')).records.map(school => school.name) }
async function loadMajors() {
  if (majorsLoading.value) return
  majorsLoading.value = true; majorsError.value = ''
  try { majorOptions.value = await getMajorOptions() }
  catch { majorsError.value = '专业选项加载失败，可重试或直接输入专业名称。' }
  finally { majorsLoading.value = false }
}
onMounted(() => { void loadMajors(); if (auth.user && !profileState.value && !profileState.loading) void loadProfile() })
function toggle(values: string[], value: string, max = Infinity) {
  const index = values.indexOf(value)
  if (index >= 0) values.splice(index, 1)
  else if (values.length < max) values.push(value)
}
async function goStep(target: number) {
  error.value = ''
  if (target > step.value) {
    schoolPicker.value?.commit(); undergraduatePicker.value?.commit(); majorPicker.value?.commit()
    error.value = validateStep(form, step.value, currentYear)
    if (error.value) return
  }
  step.value = target
  await nextTick()
  formHeading.value?.focus({ preventScroll: true })
  formHeading.value?.scrollIntoView({ behavior: 'smooth', block: 'start' })
}
function reset() {
  Object.assign(form, blankForm()); appliedProfile = false; restoredDraft = false
  error.value = ''; notice.value = '已重置本次填写。'
  if (useProfile.value) applyProfile()
}
function restoreScheme(scheme: SavedSelectionScheme) { Object.assign(form,normalizeForm(scheme.form));savedSchemesOpen.value=false;notice.value=savedSchemes.signedIn ? '已恢复账号中的择校条件，请核对后重新生成；不会沿用旧的候选结果。' : '已恢复收藏条件，请核对后重新生成。不会沿用过期院校数据。';void goStep(1) }
function tryDemoPlan() {
  Object.assign(form, { school: ['星湾理工学院（演示）'], major: '计算机技术', degree: '本科',
    graduation: String(currentYear), examYear: String(currentYear + 1), applyType: '专硕', studyMode: '全日制',
    targetMajor: ['计算机技术'], targetRegion: ['江苏', '浙江'], examPreference: '只接受408',
    scores: ['65', '60', '90', '105'], examSubjects: ['', '英语二', '数学二', '408'] })
  void review()
}

async function review() {
  for (const index of [1, 2, 3]) {
    const problem = validateStep(form, index, currentYear)
    if (problem) { await goStep(index); error.value = problem; return }
  }
  error.value = ''; generationError.value = ''; const generation = ++planGeneration; generating.value = true
  await goStep(4)
  try {
    const schools = await getPreviewSchools()
    if (generation === planGeneration) {
      const result = await loadPlanEvidence(createPlan(schools, form), undefined, () => generation === planGeneration)
      if (generation === planGeneration) { sortCandidates(result); plan.value = result }
    }
  } catch { if (generation === planGeneration) generationError.value = '院校资料读取失败，未生成候选方案。请检查服务后重试。' }
  finally { if (generation === planGeneration) generating.value = false }
}
</script>

<template>
  <div class="selection-page">
    <div class="selection-shell">
      <section class="selection-hero" :class="{ 'hero-assessment': step === 3 }" aria-labelledby="selection-title">
        <div class="hero-copy"><h1 id="selection-title"><Target aria-hidden="true" />{{ hero.title }}<Sparkles class="title-sparkle" aria-hidden="true" /></h1><p>{{ hero.description }}</p><button v-if="staticDemo && step === 1" class="primary-button" type="button" @click="tryDemoPlan">用示例条件生成方案</button>
          <div :class="{ 'assessment-intro-row': step === 3 }"><div class="hero-features"><div v-for="feature in hero.features" :key="feature.title"><component :is="feature.icon" aria-hidden="true" /><span><strong>{{ feature.title }}</strong><small>{{ feature.text }}</small></span></div></div><div v-if="step === 3" class="assessment-message"><p>接下来，一起看看你的学习情况吧～</p><span>如实记录，就是好的开始。</span></div></div>
        </div>
        <div v-if="hero.image" class="hero-companion" aria-hidden="true"><img :src="`/brand/reference-assets/characters/${hero.image}`" alt="" /><div class="speech-bubble">{{ hero.bubble }}<span>✦</span></div></div>
      </section>

      <div class="selection-layout" :class="{ 'assessment-layout': step === 3 }">
        <aside v-if="step === 3" class="companion-panel" aria-label="小怡的学习提示"><div class="companion-art"><img src="/brand/reference-assets/characters/04-holding-tablet.png" alt="" /></div><div class="companion-tip"><h2><Lightbulb />小提示</h2><ul><li>暂无模考成绩可以跳过，后续再补充。</li><li>学习进度按各科实际情况填写。</li><li>本次填写不会覆盖个人中心的长期目标。</li></ul></div></aside>

        <section class="form-card" aria-label="择校条件填写">
          <div class="selection-schemes-bar"><span>你的个性化择校之旅</span><small v-if="savedSchemes.signedIn" class="selection-sync" :class="`is-${savedSchemes.status}`">{{ savedSchemes.statusText }}</small><button v-if="savedSchemes.signedIn" type="button" @click="migration.manual()">迁移本机方案</button><button type="button" @click="savedSchemesOpen=true">我的择校方案（{{ savedSchemes.schemes.length }}）</button></div><nav class="stepper" aria-label="择校填写进度"><ol><li v-for="(label, index) in labels" :key="label" :class="{ active: step === index + 1, completed: step > index + 1 }"><button type="button" :disabled="index + 1 > step" :aria-current="step === index + 1 ? 'step' : undefined" @click="goStep(index + 1)"><span class="step-number"><Check v-if="step > index + 1" :size="17" /><template v-else>{{ index + 1 }}</template></span><span>{{ label }}</span></button></li></ol></nav>
          <div ref="formHeading" class="form-focus" tabindex="-1"><span class="sr-only">第 {{ step }} 步，{{ labels[step - 1] }}</span></div>
          <p v-if="notice" class="form-notice" role="status"><ShieldCheck :size="15" />{{ notice }}</p>
          <p v-if="profileState.error && auth.user" class="form-notice">个人资料暂未带入，可直接填写。<button type="button" @click="loadProfile">重试</button></p>

          <form novalidate @submit.prevent="step < 3 ? goStep(step + 1) : review()">
            <div v-if="step === 1" class="form-body">
              <section class="form-section"><h2><UserRound />个人基础信息</h2><div class="field-grid">
                <ProfileChoices inline id="selection-school" ref="schoolPicker" v-model="form.school" label="就读／毕业院校 *" placeholder="搜索并选择院校" :multiple="false" :search="searchSchools" />
                <ProfileChoices inline id="selection-major" ref="undergraduatePicker" v-model="undergraduateMajor" label="就读／毕业专业 *" placeholder="搜索或填写专业" :multiple="false" :options="majorNames" :aliases="majorAliases" :options-loading="majorsLoading" :options-error="majorsError" @retry="loadMajors" />
                <fieldset class="field"><legend>本科教育类型（选填）</legend><div class="chips"><button v-for="value in educationTypes" :key="value" type="button" :class="{ selected: form.educationType === value }" :aria-pressed="form.educationType === value" @click="form.educationType = form.educationType === value ? '' : value">{{ value }}</button></div></fieldset>
                <label class="field" for="selection-degree"><span class="field-label">学历层次 <b>*</b></span><select id="selection-degree" v-model="form.degree"><option disabled value="">请选择学历层次</option><option v-for="value in ['专科','本科','硕士研究生','博士研究生','其他']" :key="value">{{ value }}</option></select></label>
                <label class="field" for="selection-graduation"><span class="field-label">预计／实际毕业年份 <b>*</b></span><select id="selection-graduation" v-model="form.graduation"><option disabled value="">请选择毕业年份</option><option v-for="year in graduationYears" :key="year" :value="year">{{ year }} 年</option></select></label>
              </div></section>
              <section class="form-section english-background"><h2><BookOpen />英语背景 <span>选填</span></h2>                <div class="english-fields"><fieldset class="field"><legend>英语水平（四六级）</legend><div class="chips"><button v-for="value in ['未通过', '通过四级', '通过六级']" :key="value" type="button" :class="{ selected: form.english === value }" :aria-pressed="form.english === value" @click="form.english = form.english === value ? '' : value">{{ value }}</button></div></fieldset>
                  <div v-if="form.english === '通过四级' || form.english === '通过六级'" class="cet-scores"><label for="selection-cet4"><span>四级成绩 <small>（选填）</small></span><input id="selection-cet4" :value="form.cet4Score" @input="form.cet4Score = ($event.target as HTMLInputElement).value" type="number" min="0" max="710" step="1" placeholder="请输入四级分数" /></label><label v-if="form.english === '通过六级'" for="selection-cet6"><span>六级成绩 <small>（选填）</small></span><input id="selection-cet6" :value="form.cet6Score" @input="form.cet6Score = ($event.target as HTMLInputElement).value" type="number" min="0" max="710" step="1" placeholder="请输入六级分数" /></label></div>
                </div>
<p class="section-caption cet-optional-note">四六级情况用于记录已有英语背景，四级、六级成绩均为选填。</p></section>
            </div>

            <div v-else-if="step === 2" class="form-body">
              <section class="form-section"><h2><GraduationCap />报考基础目标</h2><div class="goal-grid">
                <label class="field" for="selection-year"><span class="field-label">考研年份 <b>*</b></span><select id="selection-year" v-model="form.examYear"><option disabled value="">请选择年份</option><option v-for="year in years" :key="year" :value="year">{{ year }} 年</option></select><small>按入学招生年份填写。</small></label>
                <fieldset class="field"><legend>报考类型 <b>*</b></legend><div class="chips"><button v-for="value in ['学硕', '专硕', '学硕/专硕']" :key="value" type="button" :class="{ selected: form.applyType === value }" :aria-pressed="form.applyType === value" @click="form.applyType = value">{{ value === '学硕/专硕' ? '都可以' : value }}</button></div></fieldset>
                <fieldset class="field"><legend>学习方式 <b>*</b></legend><div class="chips"><button v-for="value in ['全日制', '非全日制']" :key="value" type="button" :class="{ selected: form.studyMode === value }" :aria-pressed="form.studyMode === value" @click="form.studyMode = value">{{ value }}</button></div></fieldset>
                <div class="target-field"><ProfileChoices inline appearance="select" id="selection-target" ref="majorPicker" v-model="form.targetMajor" label="目标专业方向 *" placeholder="搜索或填写目标专业，可多选" :options="majorNames" :aliases="majorAliases" :options-loading="majorsLoading" :options-error="majorsError" paginated @retry="loadMajors" /></div></div></section>
              <section class="form-section"><h2><ChartColumnIncreasing />择校偏好条件</h2><div class="field-grid">
                <fieldset class="field"><legend>院校层次偏好（选填）</legend><div class="chips"><button v-for="value in schoolTiers" :key="value" type="button" :class="{ selected: form.tiers.includes(value) }" :aria-pressed="form.tiers.includes(value)" @click="toggle(form.tiers, value)"><Check v-if="form.tiers.includes(value)" :size="15" />{{ value }}</button></div></fieldset>
                <ProfileChoices inline id="selection-region" v-model="form.targetRegion" label="意向地区（选填）" placeholder="搜索并选择地区" :options="regions" :allow-custom="false" choice-layout="regions" paginated />
              </div><fieldset class="field exam-preference"><legend>考试科目偏好 <b>*</b></legend><div class="chips"><button v-for="value in ['只接受408', '优先408', '接受自命题', '都可以']" :key="value" type="button" :class="{ selected: form.examPreference === value }" :aria-pressed="form.examPreference === value" @click="form.examPreference = value">{{ value }}</button></div><small>按目标专业适用的考试科目填写；具体科目以已有资料为依据。</small></fieldset></section>
              <section class="form-section"><p class="section-caption">方案从全国院校中检索。这里填写的地区、层次和院校会影响优先顺序。</p><ProfileChoices inline id="selection-target-school" v-model="form.targetSchool" label="优先关注院校（选填）" placeholder="搜索并选择目标院校" :search="searchSchools" /></section>
              <section class="form-section"><h2><Target />择校侧重点</h2><p class="section-caption">选择你更重视的因素，建议选择 2–3 项，最多 3 项。</p><div class="chips priority-chips"><button v-for="value in priorities" :key="value" type="button" :class="{ selected: form.priorities.includes(value) }" :aria-pressed="form.priorities.includes(value)" :disabled="form.priorities.length >= 3 && !form.priorities.includes(value)" @click="toggle(form.priorities, value, 3)"><Check v-if="form.priorities.includes(value)" :size="15" />{{ value }}</button></div></section>
            </div>

            <div v-else-if="step === 3" class="form-body assessment-body">
              <section class="form-section"><h2><ChartColumnIncreasing />当前学习基础 <span>选填</span></h2><div class="foundation-fields">
                <fieldset class="field"><legend>自评学习基础</legend><div class="chips"><button v-for="value in ['基础一般', '中等水平', '基础较好']" :key="value" type="button" :class="{ selected: form.foundation === value }" :aria-pressed="form.foundation === value" @click="form.foundation = form.foundation === value ? '' : value">{{ value }}</button></div></fieldset>
              </div></section>

              <section class="form-section"><h2><Target />各科目标分数 <span>选填</span></h2><p class="section-caption">填写你希望达到的分数，和下方模考成绩分别记录，不把目标分当作当前能力。</p><div class="score-format"><label for="target-score-format">考试科目组合</label><select id="target-score-format" v-model="form.scoreFormat"><option value="four">政治 / 英语 / 数学 / 专业课</option><option value="three">政治 / 英语 / 专业综合（300 分）</option></select></div><div class="score-grid" :class="{ 'three-scores': form.scoreFormat === 'three' }"><label v-for="row in rows" :key="row.index" class="field" :for="`target-score-${row.index}`">{{ row.name }}目标分<input :id="`target-score-${row.index}`" :value="form.targetScores[row.index]" @input="form.targetScores[row.index] = ($event.target as HTMLInputElement).value" type="number" min="0" :max="row.max" step="0.5" :placeholder="`0–${row.max} 分`" /></label><div class="field total-field"><span>目标总分</span><output>{{ targetTotal(form) ?? '—' }}</output></div></div></section>
              <section class="form-section preparation-subjects"><h2><BookOpen />当前准备的考试科目 <span>选填</span></h2><p class="section-caption">选择你目前正在复习的科目，与第二步“希望报考的科目偏好”分别记录；不确定可留空或选择暂未确定。</p><div class="exam-subject-grid"><label v-for="row in preparationSubjects" :key="row.index" class="field" :for="`selection-subject-${row.index}`"><span>{{ row.name }}</span><select :id="`selection-subject-${row.index}`" v-model="form.examSubjects[row.index]"><option value="">请选择{{ row.name }}</option><option v-if="form.examSubjects[row.index] && !row.options.includes(form.examSubjects[row.index]!)" :value="form.examSubjects[row.index]">此前填写：{{ form.examSubjects[row.index] }}</option><option v-for="option in row.options" :key="option" :value="option">{{ option }}</option></select></label></div><div v-if="form.examSubjects[1] === '其他' || form.examSubjects[3] === '自命题'" class="subject-detail-grid"><label v-if="form.examSubjects[1] === '其他'" class="field" for="selection-english-other"><span>其他英语科目 <small>（选填）</small></span><input id="selection-english-other" v-model="form.otherEnglishSubject" maxlength="100" placeholder="填写科目名称或代码" /></label><label v-if="form.examSubjects[3] === '自命题'" class="field" for="selection-custom-subject"><span>自命题名称或代码 <small>（选填）</small></span><input id="selection-custom-subject" v-model="form.customSubject" maxlength="100" placeholder="填写专业课名称或代码，不确定可留空" /></label></div></section>
              <section class="form-section"><div class="section-heading"><h2><ChartColumnIncreasing />近期学习成绩 <span>选填</span></h2><span class="muted-note"><CircleHelp :size="14" />暂无成绩可跳过</span></div><p class="section-caption">填写一次与上方所选科目一致的完整模考成绩，用于逐年对照复试和录取分数。</p>
                <div class="score-format"><label for="score-format">考试科目组合</label><select id="score-format" v-model="form.scoreFormat"><option value="four">政治 / 英语 / 数学 / 专业课</option><option value="three">政治 / 英语 / 专业综合（300 分）</option></select></div>
                <div class="score-grid" :class="{ 'three-scores': form.scoreFormat === 'three' }"><label v-for="row in rows" :key="row.index" class="field" :for="`score-${row.index}`">{{ row.name }}<input :id="`score-${row.index}`" :value="form.scores[row.index]" @input="form.scores[row.index] = ($event.target as HTMLInputElement).value" type="number" min="0" :max="row.max" step="0.5" :placeholder="`0–${row.max} 分`" /></label><div class="field total-field"><span>总分（自动计算）</span><output aria-live="polite">{{ total ?? '—' }}</output></div></div>
                <details class="second-mock">
                  <summary>添加第二次同科目模考（选填）</summary>
                  <p class="section-caption">填写两次完整模考时，保底参考会按较低的一次核对余量。</p>
                  <div class="score-grid" :class="{ 'three-scores': form.scoreFormat === 'three' }">
                    <label v-for="row in rows" :key="row.index" class="field">第二次{{ row.name }}
                      <input v-model="form.secondMockScores[row.index]" type="number" min="0" :max="row.max" step="0.5" :placeholder="`0–${row.max} 分`" />
                    </label>
                  </div>
                </details>
              </section>
              <div class="assessment-grid"><section class="form-section progress-section"><h2><Layers3 />复习进度 <span>选填</span></h2><p class="section-caption">选择各科当前的复习阶段。</p><table class="progress-table"><caption class="sr-only">各科复习阶段</caption><thead><tr><th scope="col">科目</th><th v-for="stage in ['未开始', '基础阶段', '强化阶段', '冲刺阶段']" :key="stage" scope="col">{{ stage }}</th></tr></thead><tbody><tr v-for="row in rows" :key="row.index"><th scope="row">{{ row.name }}</th><td v-for="stage in ['未开始', '基础阶段', '强化阶段', '冲刺阶段']" :key="stage"><input v-model="form.progress[row.index]" type="radio" :name="`progress-${row.index}`" :value="stage" :aria-label="`${row.name}${stage}`" /></td></tr></tbody></table><button v-if="form.progress.some(Boolean)" class="text-button" type="button" @click="form.progress = ['', '', '', '']">清除进度选择</button></section>
                <div class="study-state"><section class="form-section"><h2><Clock3 />每日学习时长</h2><p class="section-caption">目前每天用于考研复习的平均时长。</p><div class="hours-control"><input id="selection-hours" v-model.number="form.hours" type="range" min="1" max="12" step="0.5" aria-label="每日学习时长（小时）" :style="{ '--range-fill': `${(form.hours - 1) / 11 * 100}%` }" /><output for="selection-hours">{{ form.hours }} 小时</output></div><div class="range-labels"><span>1 小时</span><span>6 小时</span><span>12 小时</span></div></section>
                <section class="form-section self-section"><h2><UserRound />自我评估 <span>多选，选填</span></h2><p class="section-caption">你认为自己目前的备考状态是？</p><div class="self-options"><label v-for="value in selfAssessments" :key="value"><input v-model="form.selfAssessment" type="checkbox" :value="value" />{{ value }}</label></div></section></div>
              </div>
            </div>

            <section v-if="step === 3" class="form-section"><h2><BookOpen />其他备考情况 <span>选填</span></h2><label class="sr-only" for="selection-preparation-notes">其他备考情况</label><textarea id="selection-preparation-notes" v-model="form.preparationNotes" maxlength="100" placeholder="例如跨专业、在职备考、复习难点等（100 字以内）" /></section>
            <div v-if="step === 4" class="form-body"><div v-if="generating" class="selection-generating" role="status"><Bot :size="30" /><h2>正在检索已有院校资料</h2><p>正在从全国院校筛选专业，并核对历年数据和模考成绩。</p></div><div v-else-if="generationError" class="selection-generating" role="alert"><p>{{ generationError }}</p><button type="button" class="primary-button" @click="review">重新读取资料</button></div><SelectionResults v-else-if="plan" :plan="plan" @ask="followUp" @adjust="goStep(2)" /></div>
            <div v-if="step < 4" class="form-footer"><div class="defaults-note"><label><input :checked="useProfile && !!auth.user" type="checkbox" :disabled="!auth.user" @change="useProfile = ($event.target as HTMLInputElement).checked" />使用个人中心的已有资料作为默认值</label><p v-if="!auth.user">登录后可带入个人资料；也可以直接填写。</p><p v-else>仅用于本次填写，不会覆盖个人中心保存的资料。</p></div><p v-if="error" class="form-error" role="alert">{{ error }}</p><div class="form-actions"><button v-if="step === 1" class="secondary-button" type="button" @click="reset"><RotateCcw :size="15" />重置</button><button v-else class="secondary-button" type="button" @click="goStep(step - 1)">上一步</button><button class="primary-button" type="submit">{{ step === 1 ? '下一步：设定考研目标' : step === 2 ? '下一步：学习情况评估' : '生成择校方案' }}</button></div><p v-if="step === 3" class="generation-note">下一步将按演示资料筛选候选方案；生成后可向小怡追问依据与风险。</p></div>
            <div v-if="step === 4" class="result-footer"><button type="button" class="secondary-button" @click="goStep(2)">调整条件</button><button type="button" class="primary-button" :disabled="generating" @click="review">重新生成候选方案</button></div>
          </form>
        </section>

        <aside class="assistant-card" aria-label="小怡择校助手"><h2><Bot />AI 择校助手 · 小怡</h2><p class="assistant-intro">{{ assistant.intro }}</p><div class="assistant-items"><div v-for="item in assistant.items" :key="item.title"><component :is="item.icon" /><span><h3>{{ item.title }}</h3><p>{{ item.text }}</p></span></div></div><div class="assistant-note"><h3><Lightbulb :size="18" />{{ step === 2 ? '温馨提示' : '让选择有依据' }}</h3><p>{{ step === 2 ? '这些设置仅用于本次智能择校，你可以根据当前需求灵活调整。' : '有模考成绩时，可以逐年对照复试线和录取成绩。' }}</p></div><button class="selection-ask-button" type="button" @click="followUp()"><Bot :size="17" />{{ step === 4 ? '向小怡追问方案' : '问问小怡怎么填写' }}</button><div class="assistant-sign"><Sparkles :size="16" />小怡陪你，认真走好每一步</div></aside>
      </div>
    </div>
    <Sheet v-model:open="savedSchemesOpen"><SheetContent class="selection-schemes-drawer"><SheetHeader><SheetTitle>我的择校方案</SheetTitle><SheetDescription>{{ savedSchemes.signedIn ? '方案随账号保存；恢复后重新读取真实院校资料，不保存候选快照。' : '未登录时方案仅保存在当前浏览器；恢复后重新读取真实院校资料。' }}</SheetDescription></SheetHeader><div class="selection-schemes-list"><p v-if="savedSchemes.notice" role="status">{{ savedSchemes.notice }}</p><p v-if="savedSchemes.error" role="alert">{{ savedSchemes.error }}</p><p v-if="!savedSchemes.schemes.length">暂未收藏方案。生成候选方案后可以点击“收藏方案”。</p><article v-for="scheme in savedSchemes.schemes" :key="scheme.id"><h3>{{ scheme.form.targetMajor.join('、') || '择校条件' }}</h3><p>{{ scheme.form.examYear }} 年 · {{ scheme.form.targetRegion.join('、') }}</p><p>上次筛选 {{ scheme.count }} 个条目 · {{ new Date(scheme.createdAt).toLocaleDateString('zh-CN') }}<template v-if="scheme.pending"> · 正在保存到账号…</template></p><p v-if="scheme.error" class="selection-scheme-error">{{ scheme.error }} <button type="button" @click="savedSchemes.retry(scheme.id)">重试</button></p><div v-if="savedSchemes.conflicts[scheme.id]" class="selection-scheme-conflict"><p v-if="savedSchemes.conflicts[scheme.id].type === 'DELETED'">账号中已删除该方案，本机副本仍保留。</p><p v-else>账号中已有不同内容（revision {{ savedSchemes.conflicts[scheme.id].revision }}），请选择保留方式。</p><div class="selection-conflict-actions"><template v-if="savedSchemes.conflicts[scheme.id].type === 'DELETED'"><button type="button" @click="savedSchemes.viewDeleted(scheme.id)">查看云端删除状态</button><button type="button" @click="savedSchemes.saveAsNew(scheme.id)">另存为新方案</button><button type="button" @click="savedSchemes.ignoreDeleted(scheme.id)">忽略</button></template><template v-else><button type="button" @click="savedSchemes.useLocal(scheme.id)">使用本机</button><button type="button" @click="savedSchemes.useCloud(scheme.id)">使用云端</button><button type="button" @click="savedSchemes.reselect(scheme.id)">重新选择</button></template></div><p v-if="savedSchemes.conflicts[scheme.id].reviewing" class="selection-scheme-review">本机：{{ scheme.form.targetMajor.join('、') || '择校条件' }} / {{ scheme.count }} 个条目<template v-if="savedSchemes.conflicts[scheme.id].cloud">；云端：{{ savedSchemes.conflicts[scheme.id].cloud!.title }} / {{ savedSchemes.conflicts[scheme.id].cloud!.count }} 个条目</template></p></div><div><button class="secondary-button" type="button" @click="savedSchemes.remove(scheme.id)">删除</button><button class="primary-button" type="button" @click="restoreScheme(scheme)">恢复条件</button></div></article><button v-if="savedSchemes.signedIn" class="selection-migration-entry" type="button" @click="migration.manual()">从本机迁移择校方案</button></div></SheetContent></Sheet>
    <XiaoyiAssistant ref="xiaoyi" scope="selection" title="小怡择校助手" :context="assistantContext" :context-key="assistantKey" :welcome="assistant.intro" :suggestions="assistantQuestions" :answer="answerSelection" :request="requestSelection" :bubble="step === 4 ? '想深入了解方案？继续问问我吧～' : `第 ${step} 步有疑问，来问问小怡～`" anchor=".assistant-card" />
  </div>
</template>

<style scoped src="@/features/recommendation/recommendation.css"></style>
<style>
.selection-schemes-drawer[data-slot='sheet-content']{width:min(560px,100vw);max-width:560px;height:100dvh;overflow:auto;background:#fcf8ff;color:#79538e;padding:24px}.selection-schemes-drawer [data-slot='sheet-title']{font-size:24px;color:#61327e}.selection-schemes-drawer [data-slot='sheet-description']{font-size:14px;line-height:1.9;color:#9678a7}.selection-schemes-list{display:grid;gap:14px;padding-top:10px}.selection-schemes-list>p{font-size:14px;line-height:1.8;color:#9c7caf}.selection-schemes-list article{padding:18px;background:white;border:1px solid #e5d2ef;border-radius:14px}.selection-schemes-list h3{font-size:18px;font-weight:700}.selection-schemes-list article p{font-size:14px;line-height:1.9;color:#9a7aab;margin-top:7px}.selection-schemes-list article>div{display:flex;justify-content:flex-end;gap:10px;margin-top:14px}.selection-schemes-list button{border-radius:20px;padding:8px 15px;font-size:14px}.selection-schemes-list .primary-button{background:#a568c5;color:white}.selection-schemes-list .secondary-button{border:1px solid #d5b4e6;color:#9664af}
</style>
