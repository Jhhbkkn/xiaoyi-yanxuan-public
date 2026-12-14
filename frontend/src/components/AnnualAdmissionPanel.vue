<script setup lang="ts">
import { computed } from 'vue'
import { ClipboardList, Trophy, ArrowDownToLine, ChartColumn, Users, BookOpen, ArrowRight, ChevronDown } from '@lucide/vue'
import type { AnnualSupplement } from '@/api/preview'
import { admissionRate, annualAdmissionSummary } from '@/utils/admissionMetrics'
const props = defineProps<{ row: AnnualSupplement }>()
const summary = computed(() => annualAdmissionSummary(props.row))
const rate = computed(() => admissionRate({ raw: props.row.entrantsRaw ?? null, shared: props.row.sharedFieldRefs?.entrantsRaw ?? null }, { raw: props.row.admittedRaw ?? null, shared: props.row.sharedFieldRefs?.admittedRaw ?? null }))
const subjects = computed(() => Object.entries(props.row.subjectCutoffs ?? {}).map(([name,value],i) => ({name,value,max:i<2?100:150})))
const metrics = [
  {key:'cutoff',label:'复试总分线',icon:ClipboardList},
  {key:'admittedMax',label:'录取最高分',icon:Trophy},
  {key:'admittedMin',label:'录取最低分',icon:ArrowDownToLine},
  {key:'admittedMean',label:'录取平均分',icon:ChartColumn},
] as const
const range = computed(() => {
  const { admittedMin:min, admittedMean:mean, admittedMax:max } = props.row
  return min != null && mean != null && max != null ? { min, mean, max } : null
})
const meanPosition = computed(() => {
  const score = range.value
  return score && score.max > score.min ? 30 + (score.mean - score.min) / (score.max - score.min) * 300 : 180
})
const hasPlan = computed(() => [props.row.planRaw ?? props.row.plan, props.row.recommendedRaw ?? props.row.recommended,
  props.row.actualAdmittedRaw, props.row.ratioRaw, props.row.planScopeRaw, props.row.subjectsRaw].some(v => v != null)
  || Boolean(props.row.subjects?.length || props.row.sharedScopes?.length))
function plainCount(value?: string | null) { return /^\d+$/.test(value ?? '') }
</script>
<template>
  <div class="annual-panel">
    <p v-if="row.userReview?.issues?.length" class="statistics-scope">数据待核对</p>
    <p v-if="row.statusRaw" class="scope-heading">{{ row.statusRaw }}</p>
    <div class="annual-grid">
      <div class="metric-cards">
        <article v-for="metric in metrics" :key="metric.key" class="metric-card" :class="{primary:metric.key==='cutoff'}">
          <div class="metric-title"><component :is="metric.icon" :size="20" /><span>{{ metric.key === 'cutoff' ? metric.label : `${summary.scope} · ${metric.label}` }}</span></div>
          <strong>{{ row[metric.key] ?? '—' }}<small v-if="row[metric.key] != null"> 分</small></strong>
        </article>
      </div>
      <section class="admission-block" :aria-label="`${row.year} 年复试录取情况`">
        <h4><Users :size="18" />复试录取情况</h4>
        <p v-if="summary.total" class="total-admitted">统考实际录取：<strong>{{ summary.total }}</strong><span v-if="plainCount(summary.total)"> 人</span><small v-if="summary.breakdown">（{{ summary.breakdown }}）</small></p>
        <div v-if="summary.firstChoice != null || summary.transfer != null" class="admission-split"><span>一志愿录取：<b>{{ summary.firstChoice ?? '未单列' }}</b></span><span>调剂录取：<b>{{ summary.transfer ?? '未单列' }}</b></span></div>
        <p class="statistics-scope">以下人数、录取率及录取分数范围：{{ summary.scope }}</p>
        <div class="admission-flow">
          <div><span>复试人数</span><strong>{{ row.entrantsRaw ?? '—' }}<small v-if="plainCount(row.entrantsRaw)"> 人</small></strong></div>
          <ArrowRight :size="19" class="flow-arrow" aria-hidden="true" />
          <div><span>录取人数</span><strong>{{ row.admittedRaw ?? '—' }}<small v-if="plainCount(row.admittedRaw)"> 人</small></strong></div>
          <div class="rate-card"><span>录取率</span><strong>{{ rate === null ? '—' : `${rate}%` }}</strong></div>
        </div>
      </section>
      <section v-if="subjects.length || row.subjectCutoffsRaw" class="subjects-block" :aria-label="`${row.year} 年复试单科线`">
        <h4><BookOpen :size="18" />复试单科线 <small>（最低要求）</small></h4>
        <p v-if="!subjects.length">{{ row.subjectCutoffsRaw }}</p><div v-else class="subject-cards"><article v-for="subject in subjects" :key="subject.name"><span>{{ subject.name }}</span><strong>{{ subject.value }}<small> / {{ subject.max }}</small></strong><div class="subject-track" aria-hidden="true"><span :style="{width:`${subject.value / subject.max * 100}%`}" /></div></article></div>
      </section>
      <section v-if="range" class="range-block" :aria-label="`${row.year} 年总分对比`">
        <h4><ChartColumn :size="18" />总分对比</h4>
        <svg v-if="range.min !== range.max" viewBox="0 0 360 100" role="img" :aria-label="`录取最低分${row.admittedMin}，平均分${row.admittedMean}，最高分${row.admittedMax}`">
          <line x1="30" y1="30" x2="330" y2="30" stroke="#d4b6ee" stroke-width="5" stroke-linecap="round" />
          <line x1="30" y1="30" :x2="meanPosition" y2="30" stroke="#ae79d5" stroke-width="5" stroke-linecap="round" />
          <circle cx="30" cy="30" r="5" fill="#9e65c6" /><circle cx="330" cy="30" r="5" fill="#8b4eb7" />
          <circle :cx="meanPosition" cy="30" r="7" fill="white" stroke="#a365d2" stroke-width="2" /><circle :cx="meanPosition" cy="30" r="3.5" fill="#a365d2" />
          <g text-anchor="middle" fill="#4e246b" font-size="14"><text x="30" y="57" font-weight="700">{{ row.admittedMin }}</text><text x="30" y="77">最低分</text><text :x="meanPosition" y="57" font-weight="700" fill="#8f4ac0">{{ row.admittedMean }}</text><text :x="meanPosition" y="77" fill="#8f4ac0">平均分</text><text x="330" y="57" font-weight="700">{{ row.admittedMax }}</text><text x="330" y="77">最高分</text></g>
        </svg>
        <p v-else class="equal-scores">录取最低分、平均分和最高分均为 {{ row.admittedMean }} 分</p>
      </section>
    </div>
    <section v-if="row.entrantMean != null" class="snapshot-means"><h4>进入复试均分</h4><p>总分 {{ row.entrantMean }} 分</p><p v-if="row.subjectMeans">{{ Object.entries(row.subjectMeans).filter(([name, value]) => name !== '总分' && !name.includes('占位') && value != null).map(([name, value]) => `${name} ${value}`).join(' · ') }}</p></section>
    <details v-if="hasPlan" class="additional-data" open>
      <summary><BookOpen :size="19" aria-hidden="true" /><span>{{ row.year }} 年招生计划与初试科目</span>
        <span class="details-action"><span class="when-closed">展开查看</span><span class="when-open">收起详情</span><ChevronDown :size="19" aria-hidden="true" /></span>
      </summary>
      <div class="additional-inner">
        <dl class="plan-details">
          <div v-if="(row.planRaw ?? row.plan) != null"><dt>{{ row.planScopeRaw || '计划招生人数' }}</dt><dd>{{ row.planRaw ?? row.plan }}</dd></div>
          <div v-if="(row.recommendedRaw ?? row.recommended) != null"><dt>{{ row.recommendedKind ? row.recommendedKind + '人数' : '推免人数' }}</dt><dd>{{ row.recommendedRaw ?? row.recommended }}</dd></div>
          <div v-if="row.actualAdmittedRaw != null"><dt>统考实际录取 · 招生表</dt><dd>{{ row.actualAdmittedRaw }}</dd></div>
          <div v-if="row.ratioRaw != null"><dt>复录比 · 原表</dt><dd>{{ row.ratioRaw }}<template v-if="/^\d+(\.\d+)?$/.test(row.ratioRaw)">:1</template></dd></div>
        </dl>
        <div v-if="row.subjects?.length" class="exam-subjects"><span v-for="subject in row.subjects" :key="subject.code"><b>{{ subject.code }}</b> {{ subject.name }}</span></div>
        <p v-else-if="row.subjectsRaw">初试科目原文：{{ row.subjectsRaw }}</p>
        <p v-else>该年初试科目未单列。</p>
        <div v-if="row.sharedScopes?.length" class="exam-subjects">
          <span v-for="scope in row.sharedScopes" :key="scope.id">原表合并单元格 · {{ scope.raw }}</span>
        </div>
      </div>
    </details>
  </div>
</template>
<style scoped>
.annual-panel{padding:1.15rem;color:#51296d;background:linear-gradient(120deg,#fff,#fefbff);font-size:.875rem}.annual-grid{display:grid;grid-template-columns:minmax(0,1.45fr) minmax(0,1fr);gap:1.35rem 1.3rem}.annual-grid>section,.metric-cards{min-width:0}h4{display:flex;align-items:center;gap:.45rem;font-weight:750;color:#42175f;font-size:.9375rem;margin-bottom:.65rem}h4 svg{color:#a369ce;flex-shrink:0}h4 small{font-weight:500;font-size:.875rem}.metric-cards{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:.65rem}.metric-card{border:1px solid #f0e7f8;border-radius:.8rem;box-shadow:0 3px 12px #713f9a07;padding:1rem .6rem;min-width:0;background:#fff}.metric-card.primary{background:linear-gradient(135deg,#f2e6fc,#fcf9ff);border-color:#f4ecfa}.metric-title{display:flex;align-items:center;gap:.4rem;font-weight:650;font-size:.875rem;white-space:nowrap}.metric-title svg{color:#995aca;flex-shrink:0;width:17px}.metric-card strong{display:block;font-size:1.9rem;font-weight:800;line-height:1.2;margin:.75rem 0 0;color:#5d2387;font-variant-numeric:tabular-nums}.metric-card.primary strong{font-size:2.4rem}.metric-card small{font-size:.875rem;font-weight:500}.admission-block,.range-block{border-left:1px solid #f0e7f8;padding-left:1.2rem}.admission-flow{display:grid;grid-template-columns:minmax(0,1fr) 16px minmax(0,1fr) minmax(0,1.15fr);gap:.5rem;align-items:center}.admission-flow>div{min-width:0;padding:.7rem .25rem;border:1px solid #e8d5f6;border-radius:.65rem;text-align:center;background:#fff}.admission-flow span{display:block;font-size:.875rem}.admission-flow strong{display:block;font-size:1.55rem;line-height:1.2;margin-top:.4rem;color:#62278e;overflow-wrap:anywhere;font-variant-numeric:tabular-nums}.admission-flow small{font-size:.8125rem;font-weight:400}.flow-arrow{color:#9e61c8}.admission-flow .rate-card{background:linear-gradient(130deg,#f0e2fc,#eedbfc);border-color:transparent}.rate-card strong{font-size:1.7rem}.subject-cards{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:.6rem}.subject-cards article{padding:.75rem;background:#f8f2fc;border-radius:.65rem;min-width:0}.subject-cards strong{display:block;font-size:1.3rem;line-height:1.3;margin-top:.2rem;color:#6b2e95}.subject-cards small{font-size:.875rem;font-weight:400}.subject-track{height:6px;border-radius:5px;background:#ede1f5;margin-top:.55rem;overflow:hidden}.subject-track span{display:block;height:100%;background:linear-gradient(90deg,#a467cc,#bd91de);border-radius:inherit}.range-block>svg{display:block;width:100%;height:auto;max-height:125px}.equal-scores{padding:1rem 0;line-height:1.8}.additional-data{margin-top:1.1rem;color:#774494;font-size:.875rem}.additional-data summary{display:flex;align-items:center;gap:.6rem;padding:.85rem 1rem;border:1px solid #dfc6f0;border-radius:.65rem;background:linear-gradient(105deg,#f7edff,#f0e2fb);color:#77399f;font-size:.9375rem;font-weight:650;cursor:pointer;list-style:none;transition:background .15s,border-color .15s}.additional-data summary::-webkit-details-marker{display:none}.additional-data summary:hover{background:#eddbfa;border-color:#cfa9e9}.additional-data summary>svg{flex-shrink:0}.details-action{margin-left:auto;display:flex;align-items:center;gap:.4rem;white-space:nowrap;font-size:.875rem}.additional-data .when-open{display:none}.additional-data[open] .when-open{display:inline}.additional-data[open] .when-closed{display:none}.additional-data[open] .details-action>svg{transform:rotate(180deg)}.additional-data[open] summary{border-radius:.65rem .65rem 0 0;background:#efdefb}.additional-inner{padding:1rem;border:1px solid #e9daf3;border-top:0;border-radius:0 0 .65rem .65rem}.plan-details{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:.8rem}.plan-details dt{color:#866b98}.plan-details dd{font-size:1.1rem;color:#622a85;font-weight:700;margin-top:.3rem;overflow-wrap:anywhere}.exam-subjects{display:flex;gap:.6rem;flex-wrap:wrap;margin-top:.8rem}.exam-subjects span{padding:.4rem .6rem;background:#f6f0fa;border-radius:.4rem}.exam-subjects b{color:#9e64c5}.additional-inner>p{margin-top:.6rem}summary:focus-visible{outline:2px solid #aa7bc8;outline-offset:4px}
@container admissions (max-width:1050px){.annual-grid{grid-template-columns:minmax(0,1.35fr) minmax(0,1fr)}.metric-title{font-size:.875rem;gap:.2rem}.metric-title svg{width:15px}.metric-card strong{font-size:1.65rem}.metric-card.primary strong{font-size:2rem}.admission-flow strong{font-size:1.25rem}.rate-card strong{font-size:1.4rem}}
@container admissions (max-width:850px){.annual-grid{grid-template-columns:minmax(0,1fr)}.admission-block,.range-block{border-left:0;padding-left:0}.metric-title{font-size:.875rem}.metric-card strong{font-size:1.9rem}.admission-flow strong{font-size:1.6rem}.range-block>svg{max-height:120px}.admission-block{order:3}.subjects-block{order:2}.range-block{order:4}}
@media(max-width:600px){.annual-panel{padding:1rem}.metric-cards,.subject-cards{grid-template-columns:repeat(2,minmax(0,1fr))}.metric-title{font-size:.875rem}.metric-card{padding:.9rem .65rem}.metric-card.primary strong{font-size:2.3rem}.metric-card strong{font-size:1.9rem}.plan-details{grid-template-columns:repeat(2,minmax(0,1fr))}.admission-flow{gap:.35rem}.admission-flow strong{font-size:1.3rem}.admission-flow span{font-size:.8125rem}.rate-card strong{font-size:1.5rem}.subject-cards article{padding:.8rem}}
</style>

<style scoped>
@media(max-width:600px){.additional-data summary{padding:.8rem .7rem;gap:.45rem;font-size:.875rem;align-items:flex-start}.details-action{font-size:.8125rem}.details-action>span{display:none!important}.additional-inner{padding:.85rem}}
</style>


<style scoped>
.total-admitted{margin-bottom:.6rem;line-height:1.8}.total-admitted strong{font-size:1.5rem;color:#62278e}.total-admitted small{margin-left:.4rem;font-size:.875rem}.statistics-scope{margin-bottom:.6rem;color:#866b98;line-height:1.6}.metric-title{white-space:normal}
</style>

<style scoped>
.admission-split{display:flex;gap:.5rem 1rem;flex-wrap:wrap;margin:.5rem 0;font-size:.875rem;color:#744394}.snapshot-means{margin-top:1rem;padding:.8rem;background:#faf5fd;border-radius:.6rem;line-height:1.8}
</style>
