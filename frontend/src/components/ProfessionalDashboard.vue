<script setup lang="ts">
import DataReferenceNotice from '@/components/DataReferenceNotice.vue'
import { computed } from 'vue'
import { GraduationCap, ClipboardList, Users, Layers3, Trophy, ArrowRight, ChartColumn, BookOpen, FileText } from '@lucide/vue'
import type { PreviewMajor } from '@/api/preview'
import { admissionRate, displayField, numericField, subjectScores, totalScore } from '@/utils/admissionMetrics'

const props = withDefaults(defineProps<{ major: PreviewMajor; showReferenceNotice?: boolean }>(), {
  showReferenceNotice: true,
})
const fields = computed(() => props.major.fields)
const corrections = computed(() => Object.entries(fields.value).filter(([,field]) => field.detail?.adminCorrection).map(([label,field]) => ({label,raw:field.raw,original:field.detail?.originalRaw,correction:field.detail!.adminCorrection!})))
const summary = computed(() => [
  { key: '27拟招生人数', label: '2027 拟招生人数', icon: GraduationCap, unit: '人' },
  { key: '26复试人数', label: '2026 复试人数', icon: ClipboardList, unit: '人' },
  { key: '26录取人数', label: '2026 录取人数', icon: Users, unit: '人' },
  { key: '26复录比', label: '2026 复录比', icon: Layers3, unit: '' },
].map(item => ({ ...item, text: item.key === '26复录比' && numericField(fields.value[item.key]) !== null
  ? `${numericField(fields.value[item.key])}:1` : displayField(fields.value[item.key]), shared: fields.value[item.key]?.shared })))
const hasSubjectScores = computed(() => '26进复单科及总分均分' in fields.value)
const admittedMean = computed(() => totalScore(fields.value['26拟录取均分']))
const entrantMean = computed(() => totalScore(fields.value['26进复单科及总分均分']))
const subjects = computed(() => subjectScores(fields.value['26进复单科及总分均分']))
const comparisons = computed(() => [
  { label: '复试线', value: totalScore(fields.value['26复试线']), key: '26复试线' },
  ...(hasSubjectScores.value ? [{ label: '进入复试均分', value: entrantMean.value, key: '26进复单科及总分均分' }] : []),
  { label: '拟录取均分', value: admittedMean.value, key: '26拟录取均分' },
])
const notes = computed(() => comparisons.value.filter(item => fields.value[item.key]?.shared || (item.value === null && displayField(fields.value[item.key]) !== '暂无数据')))
const rate = computed(() => admissionRate(fields.value['26复试人数'], fields.value['26录取人数']))
const history = ['25复试线', '25均分', '25人数']
const safeHttpUrl = (value?: string | null) => (typeof value === 'string' && /^https?:\/\//i.test(value.trim()) ? value.trim() : '')
</script>

<template>
  <article class="dashboard" aria-label="专业数据概览">
    <div class="dashboard-heading"><div><span class="eyebrow">专业数据概览</span><h2>{{ major.name }}</h2></div><span class="major-code">{{ major.code || (major.codeRaw ? `${major.codeRaw}（待核对）` : '暂无代码') }}</span></div>
    <DataReferenceNotice v-if="showReferenceNotice" />
    <section class="exam-section" aria-label="考试科目">
      <div class="exam-title"><BookOpen :size="19" aria-hidden="true" /><h3>考试科目</h3></div>
      <div class="exam-grid">
        <div class="exam-item"><span>公共课代码</span><strong>{{ major.publicSubject || '暂无数据' }}</strong></div>
        <div class="exam-item"><span>专业课</span><strong>{{ [major.subject, major.subjectName].filter(Boolean).join(' ') || '暂无数据' }}</strong></div>
      </div>
      <p v-if="displayField(fields['备注']) !== '暂无数据'" class="exam-remark"><FileText :size="16" aria-hidden="true" /><span><b>备注：</b>{{ displayField(fields['备注']) }}</span></p>
      <p v-if="major.subjectYear" class="data-note">专业课标注年份：{{ major.subjectYear }} 年</p>
      <details v-if="major.subjectBasis && !major.subjectBasis.startsWith('用户指定')" class="subject-basis"><summary>查看科目依据</summary><p class="data-note">{{ major.subjectBasis }}</p></details>
      <p v-if="major.subjectPending" class="data-note">专业课代码或适用范围待核对，详见院校资料核查说明。</p>
      <p class="exam-caption">公共课组合以资料中的代码展示，具体科目及年份请以院校公告为准。</p>
    </section>
    <p v-for="span in major.crossFields || []" :key="span.fields.join()" class="data-note">截图跨列原文 {{ span.raw }}（{{ span.fields.join('、') }}）。{{ span.description || '字段归属待核对。' }}</p>
    <section v-if="corrections.length" class="correction-note" aria-label="资料修正说明"><h3>资料修正 · 待核对</h3><p>以下字段保留原始记录，修正值暂不用于数值排名。请结合来源核对具体年份与适用范围。</p><div v-for="item in corrections" :key="item.label"><strong>{{ item.label }}</strong><p>原始记录：{{ item.original ?? '未记录' }}；修正记录：{{ item.raw }}</p><p>修正原因：{{ item.correction.reason }}</p><a v-if="safeHttpUrl(item.correction.sourceUrl)" :href="safeHttpUrl(item.correction.sourceUrl)" target="_blank" rel="noopener noreferrer">查看修正来源</a></div></section>
    <div class="summary-grid"><div v-for="item in summary" :key="item.key" class="summary-tile">
      <component :is="item.icon" :size="28" class="metric-icon" aria-hidden="true" />
      <div class="metric-copy"><span class="metric-label">{{ item.label }}</span><strong :class="{ 'text-value': numericField(fields[item.key]) === null }">{{ item.text }}<small v-if="item.unit && numericField(fields[item.key]) !== null"> {{ item.unit }}</small></strong><p v-if="fields[item.key]?.status?.includes('待核对')" class="data-note">字段口径待核对</p><p v-if="item.shared" class="data-note">共同数据：{{ item.shared }}</p></div>
    </div></div>

    <div class="chart-layout" :class="{'without-subject-scores': !hasSubjectScores}">
      <section v-if="hasSubjectScores" class="panel score-panel"><h3>2026 年各科均分</h3><p class="panel-caption">进入复试考生 · {{ subjects.map(subject => subject.name).join(' / ') }}</p>
        <div class="subject-list"><div v-for="subject in subjects" :key="subject.name" class="subject-row"><span>{{ subject.name }}</span><div class="score-track" aria-hidden="true"><div v-if="subject.value !== null" :style="{ width: `${subject.value / subject.max * 100}%` }" /></div><span class="score-value"><template v-if="subject.value !== null"><b>{{ subject.value }}</b><small> / {{ subject.max }}</small></template><small v-else>暂无数据</small></span></div></div>
        <p v-if="displayField(fields['26进复单科及总分均分']) !== '暂无数据'" class="data-note">进入复试均分原文：{{ displayField(fields['26进复单科及总分均分']) }}<span v-if="fields['26进复单科及总分均分']?.status?.includes('待核对')">（待核对）</span></p>
        <p v-if="fields['26进复单科及总分均分']?.shared" class="data-note">共同数据：{{ fields['26进复单科及总分均分']?.shared }}</p>
        <div class="mean-grid"><div><ChartColumn :size="25" aria-hidden="true" /><span>进入复试总分均分</span><strong>{{ entrantMean ?? '暂无数据' }}<small v-if="entrantMean !== null"> 分</small></strong></div><div><Trophy :size="25" aria-hidden="true" /><span>拟录取平均分</span><strong>{{ admittedMean ?? '暂无数据' }}<small v-if="admittedMean !== null"> 分</small></strong></div></div>
      </section>
      <div class="right-panels"><section class="panel"><h3>2026 年总分对比</h3><p class="panel-caption">500 分制 · 柱高按相同刻度展示</p>
        <div class="bar-chart"><div class="axis" aria-hidden="true"><span v-for="tick in [500,375,250,125,0]" :key="tick">{{ tick }}</span></div><div class="plot"><div class="grid-lines" aria-hidden="true"><i v-for="n in 5" :key="n" /></div><div class="bar-columns" :style="{gridTemplateColumns: `repeat(${comparisons.length}, minmax(0, 1fr))`}"><div v-for="(item, index) in comparisons" :key="item.key" class="bar-column"><div class="bar-space"><div v-if="item.value !== null" class="bar" :class="`bar-${index}`" :style="{ height: `${item.value / 500 * 100}%` }"><b>{{ item.value }}</b></div><span v-else class="missing-bar">暂无数据</span></div><span class="bar-label">{{ item.label }}</span><span class="sr-only">{{ item.value !== null ? `${item.value} 分` : '暂无数据' }}</span></div></div></div></div>
        <p v-for="note in notes" :key="note.key" class="data-note">{{ note.label }}：{{ fields[note.key]?.shared || displayField(fields[note.key]) }}</p>
      </section>
      <section class="panel"><h3>2026 年复试录取流程</h3><div class="admission-flow"><div class="flow-step"><ClipboardList :size="21" aria-hidden="true" /><span>复试人数</span><strong>{{ displayField(fields['26复试人数']) }}</strong></div><ArrowRight class="flow-arrow" :size="20" aria-hidden="true" /><div class="flow-step"><Users :size="21" aria-hidden="true" /><span>录取人数</span><strong>{{ displayField(fields['26录取人数']) }}</strong></div><ArrowRight class="flow-arrow" :size="20" aria-hidden="true" /><div class="flow-step rate-step"><GraduationCap :size="21" aria-hidden="true" /><span>录取率</span><strong>{{ rate === null ? '暂无数据' : `${rate}%` }}</strong></div></div><p class="data-note">录取率 = 录取人数 ÷ 复试人数；人数口径含额外说明或为共同数据时不计算。</p></section></div>
    </div>
    <details class="extra-data"><summary>2025 年历史数据</summary><dl><div v-for="key in history" :key="key"><dt>{{ key.replace('25', '2025 年') }}</dt><dd>{{ displayField(fields[key]) }}</dd><p v-if="fields[key]?.shared" class="data-note">共同数据：{{ fields[key]?.shared }}</p></div></dl></details>
  </article>
</template>

<style scoped>
.correction-note{border:1px solid #d6b9eb;border-radius:14px;background:#faf5fe;padding:18px;margin:18px 0;font-size:.9375rem;line-height:1.8;overflow-wrap:anywhere}.correction-note h3{font-weight:700;font-size:1.05rem}.correction-note>div{border-top:1px solid #e9dcf3;margin-top:12px;padding-top:12px}.correction-note a{color:#824ab7;text-decoration:underline}
.subject-basis{margin-top:.65rem;font-size:.75rem;color:#795896}.subject-basis summary{cursor:pointer}
.exam-section{margin:0 0 1rem;padding:1rem 1.1rem;border:1px solid #eadff4;border-radius:1rem;background:linear-gradient(120deg,#fdfaff,#f8f1fc)}
.exam-title{display:flex;align-items:center;gap:.5rem;color:#9658c1}.exam-title h3{color:#50296d;font-size:1rem;font-weight:750}
.exam-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:.7rem;margin-top:.8rem}.exam-item{min-width:0;padding:.7rem .85rem;border-radius:.7rem;background:rgba(255,255,255,.85)}.exam-item span{display:block;font-size:.75rem;color:#8c789b}.exam-item strong{display:block;margin-top:.25rem;font-size:.95rem;color:#593477;overflow-wrap:anywhere}
.exam-remark{display:flex;align-items:flex-start;gap:.45rem;margin:.8rem 0 0;color:#765486;font-size:.8rem;line-height:1.6;overflow-wrap:anywhere}.exam-remark svg{flex-shrink:0;margin-top:.13rem;color:#a363cc}.exam-caption{margin:.65rem 0 0;color:#9783a5;font-size:.72rem;line-height:1.5}
@media(max-width:450px){.subject-basis{margin-top:.65rem;font-size:.75rem;color:#795896}.subject-basis summary{cursor:pointer}
.exam-section{padding:.85rem}.exam-grid{gap:.5rem}.exam-item{padding:.65rem}.exam-item strong{font-size:.85rem}}
.dashboard{padding:1.4rem;background:rgba(255,255,255,.96);border:1px solid #eee4f5;border-radius:1.2rem;color:#593477;min-width:0}.dashboard-heading{display:flex;justify-content:space-between;align-items:center;gap:1rem;margin-bottom:1.1rem}.eyebrow{display:block;border-left:4px solid #a45ed0;padding-left:.65rem;font-weight:750;font-size:1.15rem}.dashboard h2{font-size:1rem;margin:.6rem 0 0;color:#79658b}.major-code{font-size:.8rem;padding:.3rem .7rem;background:#f5ecfc;border-radius:2rem}.summary-grid{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:.7rem}.summary-tile{display:flex;align-items:center;gap:.65rem;background:linear-gradient(120deg,#faf6fe,#f4eafa);padding:1rem .8rem;border-radius:.85rem;min-width:0}.metric-icon{color:#a363cc;flex-shrink:0}.metric-copy{min-width:0}.metric-label{font-size:.78rem;display:block}.metric-copy strong{display:block;font-size:1.75rem;line-height:1.25;margin-top:.3rem;color:#542775;overflow-wrap:anywhere;font-variant-numeric:tabular-nums}.metric-copy strong.text-value{font-size:1rem}.metric-copy strong small{font-size:.8rem;font-weight:500}.chart-layout{display:grid;grid-template-columns:1fr 1.08fr;gap:1rem;margin-top:1rem;align-items:stretch}.panel{border:1px solid #eadff4;border-radius:1rem;padding:1.1rem;min-width:0;background:white;box-shadow:0 3px 10px #66358c05}.panel h3{font-weight:750;font-size:1rem;color:#50296d}.panel-caption{font-size:.75rem;color:#9783a5;margin-top:.35rem}.subject-list{display:grid;gap:1.5rem;margin:1.8rem 0}.subject-row{display:grid;grid-template-columns:minmax(3rem,auto) minmax(30px,1fr) 5rem;align-items:center;gap:.6rem;font-size:.85rem}.score-track{height:12px;border-radius:10px;background:#eeebf0;overflow:hidden}.score-track>div{height:100%;background:linear-gradient(90deg,#c198de,#9153af);border-radius:inherit}.score-value{text-align:right;font-variant-numeric:tabular-nums}.score-value small{font-size:.75rem}.mean-grid{display:grid;grid-template-columns:1fr 1fr;gap:.7rem;margin-top:1.6rem}.mean-grid>div{display:grid;grid-template-columns:auto 1fr;column-gap:.5rem;align-items:center;background:linear-gradient(120deg,#faf6fe,#f4eafa);padding:1rem .8rem;border-radius:.85rem}.mean-grid svg{grid-row:span 2;color:#a363cc}.mean-grid span{font-size:.75rem}.mean-grid strong{font-size:1.7rem;overflow-wrap:anywhere}.mean-grid strong small{font-size:.8rem}.right-panels{display:grid;gap:1rem;min-width:0}.bar-chart{display:flex;gap:.5rem;margin-top:1.3rem}.axis{height:160px;display:flex;flex-direction:column;justify-content:space-between;font-size:.7rem;color:#9a88a7;width:1.8rem;flex-shrink:0}.plot{position:relative;flex:1;min-width:0}.grid-lines{position:absolute;inset:0 0 auto;height:160px;display:flex;flex-direction:column;justify-content:space-between}.grid-lines i{border-top:1px solid #f0e8f7;width:100%}.bar-columns{position:relative;display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:.6rem}.bar-space{height:160px;display:flex;align-items:flex-end;justify-content:center}.bar{width:65%;max-width:80px;background:#e2c9f5;border-radius:.5rem .5rem 0 0;position:relative;min-height:1px}.bar-1{background:#ba88d9}.bar-2{background:#8950a4}.bar b{position:absolute;bottom:100%;left:50%;transform:translateX(-50%);font-size:1rem;color:#592b7b}.bar-label{display:block;text-align:center;margin-top:.6rem;font-size:.7rem;line-height:1.5}.missing-bar{align-self:center;font-size:.7rem;color:#a18fad}.admission-flow{display:flex;gap:.35rem;align-items:center;margin:1rem 0}.flow-step{flex:1;min-width:0;display:flex;flex-direction:column;gap:.2rem;padding:.65rem .5rem;border-radius:.7rem;background:#f4eafa}.flow-step svg{color:#a465cf}.flow-step span{font-size:.75rem}.flow-step strong{font-size:1.3rem;overflow-wrap:anywhere;font-variant-numeric:tabular-nums}.flow-arrow{flex-shrink:0;color:#a16bc6}.rate-step{background:linear-gradient(120deg,#bd8cde,#9b58c0);color:white}.rate-step svg{color:white}.data-note{font-size:.7rem;color:#947f9f;line-height:1.6;margin-top:.5rem;overflow-wrap:anywhere}.extra-data{margin-top:1.2rem;border-top:1px solid #eee4f5;padding-top:1rem}.extra-data summary{cursor:pointer;font-size:.85rem;font-weight:700}.extra-data dl{display:grid;grid-template-columns:repeat(auto-fit,minmax(130px,1fr));gap:.7rem;margin-top:1rem}.extra-data dl>div{padding:.7rem;background:#faf7fd;border-radius:.6rem}.extra-data dt{font-size:.75rem;color:#94809f}.extra-data dd{font-size:.85rem;margin-top:.3rem;overflow-wrap:anywhere}.remark{font-size:.8rem;color:#897297;margin-top:1rem}.sr-only{position:absolute;width:1px;height:1px;padding:0;margin:-1px;overflow:hidden;clip:rect(0,0,0,0);white-space:nowrap;border:0}
@media(max-width:1200px){.summary-grid{grid-template-columns:repeat(2,minmax(0,1fr))}.chart-layout{grid-template-columns:1fr}.subject-list{gap:1.1rem}.mean-grid{margin-top:1rem}}
@media(max-width:450px){.dashboard{padding:1rem}.summary-tile{padding:.75rem .6rem}.metric-icon{width:22px}.metric-copy strong{font-size:1.5rem}.metric-label{font-size:.72rem}.mean-grid>div{grid-template-columns:1fr}.mean-grid svg{display:none}.mean-grid strong{font-size:1.4rem}.panel{padding:.85rem}.flow-arrow{width:14px}.flow-step strong{font-size:1.1rem}.subject-row{gap:.4rem;grid-template-columns:minmax(2.6rem,6rem) minmax(20px,1fr) 4.7rem}}
</style>

<style scoped>
.correction-note{border:1px solid #d6b9eb;border-radius:14px;background:#faf5fe;padding:18px;margin:18px 0;font-size:.9375rem;line-height:1.8;overflow-wrap:anywhere}.correction-note h3{font-weight:700;font-size:1.05rem}.correction-note>div{border-top:1px solid #e9dcf3;margin-top:12px;padding-top:12px}.correction-note a{color:#824ab7;text-decoration:underline}
.chart-layout.without-subject-scores { grid-template-columns: 1fr; }
.without-subject-scores .right-panels { grid-template-columns: repeat(2, minmax(0, 1fr)); }
@media (max-width: 900px) { .without-subject-scores .right-panels { grid-template-columns: 1fr; } }
</style>
