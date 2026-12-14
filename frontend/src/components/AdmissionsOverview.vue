<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { GraduationCap, Users, ChartColumn, ChevronDown, ChevronRight, ChevronUp } from '@lucide/vue'
import type { AnnualSupplement, PreviewMajor } from '@/api/preview'
import AnnualAdmissionPanel from '@/components/AnnualAdmissionPanel.vue'
import AdmissionHistorySummary from '@/components/AdmissionHistorySummary.vue'
const props=defineProps<{rows:AnnualSupplement[];major:PreviewMajor;college:string}>()
const byYear = computed(() => {
  const groups = new Map<number, AnnualSupplement[]>()
  for (const row of [...props.rows].sort((a,b) => b.year-a.year)) {
    const group = groups.get(row.year) ?? []
    group.push(row)
    groups.set(row.year, group)
  }
  return [...groups].map(([year, rows]) => ({ year, rows }))
})
const scopes = computed(() => [...new Set(props.rows.map(row => row.direction || ''))])
const selectedScope = ref('')
const summaryRows = computed(() => byYear.value.flatMap(({rows}) => {
  const row = rows.find(item => (item.direction || '') === selectedScope.value)
  return row ? [row] : []
}))
watch(scopes, available => {
  if (!available.includes(selectedScope.value)) selectedScope.value = available.includes('') ? '' : available[0] ?? ''
}, {immediate: true})
function scopeLabel(row: AnnualSupplement) {
  return [row.directionRaw, row.population].filter(Boolean).join(' · ') || row.direction || '专业汇总'
}
function labelForScope(scope: string) {
  const row = props.rows.find(item => (item.direction || '') === scope)
  return scope && row ? scopeLabel(row) : '专业汇总'
}
const expandedYears=ref<number[]>([])
const latestYear=computed(()=>byYear.value[0]?.year??2026)
const plan=computed(()=>props.major.fields['27拟招生人数'])
const campusImage=`${import.meta.env.BASE_URL}brand/reference-assets/backgrounds/07-campus-garden.png`
watch(()=>props.major.id,()=>{expandedYears.value=[]})
function isOpen(year:number){return expandedYears.value.includes(year)}
function selectYear(year:number){expandedYears.value=[year]}
function toggle(year:number){expandedYears.value=isOpen(year)?expandedYears.value.filter(value=>value!==year):[...expandedYears.value,year]}
</script>
<template>
  <section class="admissions-overview" aria-label="招生计划与历年成绩">
    <div class="intro-grid" :class="{ 'without-plan': plan?.raw == null }">
      <header class="grades-hero" :style="{'--campus-image':`url('${campusImage}')`}"><GraduationCap :size="30" /><div><h2>招生计划与历年成绩</h2><p>查看该专业的招生计划、复试分数线与录取情况，<br class="desktop-break" />了解历年数据变化。</p></div></header>
      <section v-if="plan && plan.raw != null" class="future-plan" aria-label="2027 年拟招生计划"><div><Users :size="21" /><h3>2027 年拟招生计划</h3><span>计划数据</span></div><p><strong>{{ plan.raw }}</strong><small v-if="/^\d+$/.test(String(plan.raw ?? ''))"> 人</small></p></section>
    </div>
    <header class="annual-heading"><div><ChartColumn :size="23" /><h3>近三年（2024—2026）招生与录取数据</h3><p>选择年份查看招生与录取情况。</p></div><nav v-if="byYear.length" class="year-tabs" aria-label="选择成绩年份"><button v-for="row in byYear" :key="row.year" type="button" :class="{active:isOpen(row.year)}" :aria-pressed="isOpen(row.year)" :aria-controls="`annual-details-${major.id}-${row.year}`" @click="selectYear(row.year)">{{ row.year }} 年<span v-if="row.year===latestYear">（最新）</span></button></nav></header>
    <div class="year-accordions">
      <section v-for="row in byYear" :key="row.year" class="year-accordion" :class="{expanded:isOpen(row.year)}">
        <h4><button :id="`annual-toggle-${major.id}-${row.year}`" type="button" class="year-toggle" :aria-expanded="isOpen(row.year)" :aria-controls="`annual-details-${major.id}-${row.year}`" @click="toggle(row.year)"><component :is="isOpen(row.year)?ChevronDown:ChevronRight" :size="18" /><strong>{{ row.year }} 年</strong><span class="year-badge" :class="{latest:row.year===latestYear}">{{ row.year===latestYear?'最新数据':'历史数据' }}</span><span v-if="!isOpen(row.year)" class="collapsed-caption">点击展开查看 {{ row.year }} 年招生与录取数据</span><component :is="isOpen(row.year)?ChevronUp:ChevronDown" class="end-chevron" :size="19" /></button></h4>
        <div v-if="isOpen(row.year)" :id="`annual-details-${major.id}-${row.year}`" role="region" :aria-labelledby="`annual-toggle-${major.id}-${row.year}`"><div v-for="entry in row.rows" :key="entry.direction" class="annual-scope">
            <h5 v-if="row.rows.length > 1 || entry.direction" class="scope-heading">{{ scopeLabel(entry) }}</h5>
            <AnnualAdmissionPanel :row="entry" />
          </div></div>
      </section>
    </div>
    <label v-if="scopes.length > 1" class="summary-scope">
      汇总与图表口径
      <select v-model="selectedScope">
        <option v-for="scope in scopes" :key="scope" :value="scope">{{ labelForScope(scope) }}</option>
      </select>
    </label>
    <AdmissionHistorySummary v-if="summaryRows.length" :rows="summaryRows" />
    <p v-else class="empty-grades">暂无近三年（2024—2026 年）可展示的招生与录取数据，请以院校官方公告为准。</p>
  </section>
</template>
<style scoped>
.admissions-overview{container-type:inline-size;container-name:admissions;min-width:0;color:#51236f}.intro-grid{display:grid;grid-template-columns:minmax(0,2.35fr) minmax(0,1fr);gap:1rem;margin-bottom:1.4rem}.grades-hero,.future-plan{border:1px solid #f1e8f7;box-shadow:0 3px 12px #74409705;border-radius:.9rem;background:#fff;min-width:0}.grades-hero{display:flex;gap:1rem;padding:1.5rem 1.3rem;background-image:linear-gradient(90deg,#fffdff 22%,#fdf9fff0 49%,#fbf4ff12 100%),var(--campus-image);background-size:cover;background-position:center 55%;overflow:hidden}.grades-hero>svg{color:#a573c9;flex-shrink:0;margin-top:.1rem}.grades-hero h2{font-size:1.5rem;font-weight:800;color:#431362;line-height:1.35}.grades-hero p{font-size:.875rem;line-height:1.85;margin-top:.6rem;color:#725189}.future-plan{padding:1rem}.future-plan>div{display:flex;align-items:center;gap:.5rem;flex-wrap:wrap}.future-plan svg{color:#a169cd}.future-plan h3{font-size:1rem;font-weight:750;color:#4c1b69}.future-plan>div>span{font-size:.8125rem;color:#2c9f69;background:#dff7e9;padding:.15rem .5rem;border-radius:2rem;margin-left:auto}.future-plan p{border-radius:.65rem;background:linear-gradient(100deg,#f6ecfe,#f8f2ff);margin-top:.65rem;padding:.2rem 1rem}.future-plan strong{font-size:2.6rem;font-weight:800;color:#6e279e;line-height:1.15}.future-plan small{font-size:.9375rem;color:#8b54b0}.annual-heading{display:flex;align-items:center;justify-content:space-between;gap:1rem;margin:.2rem 0 .9rem}.annual-heading>div{display:flex;align-items:center;gap:.6rem;flex-wrap:wrap;min-width:0}.annual-heading svg{color:#aa74ce}.annual-heading h3{font-size:1.2rem;color:#42145e;font-weight:800}.annual-heading p{font-size:.875rem;color:#9475a5}.year-tabs{display:flex;gap:.6rem;flex-shrink:0}.year-tabs button{padding:.6rem .9rem;background:#f6effc;border-radius:.65rem;color:#8651a6;font-size:.875rem;white-space:nowrap;font-weight:650}.year-tabs button.active{background:linear-gradient(120deg,#a16ad0,#8742bb);color:white;box-shadow:0 3px 9px #9a65bf15}.year-accordions{display:grid;gap:.6rem}.year-accordion{border-radius:.8rem;overflow:hidden;background:#fff;border:1px solid transparent}.year-accordion.expanded{border-color:#e9d7f8;box-shadow:0 3px 10px #74409707}.year-toggle{display:flex;align-items:center;width:100%;gap:.7rem;padding:.75rem 1.2rem;background:linear-gradient(105deg,#f7f1fc,#f0e4fb);color:#4a1d69;text-align:left;border-radius:.7rem}.expanded .year-toggle{border-radius:.7rem .7rem 0 0;background:linear-gradient(105deg,#f4edfb,#edddfc)}.year-toggle>svg{color:#a474c7;flex-shrink:0}.year-toggle>strong{font-size:1.15rem;font-weight:800}.year-badge{font-size:.8125rem;background:#ede1fa;color:#a37cc1;border-radius:.3rem;padding:.2rem .5rem;white-space:nowrap}.year-badge.latest{background:#c8f2dc;color:#25a469}.collapsed-caption{margin-left:auto;font-size:.875rem;color:#9b7eaf}.end-chevron{margin-left:auto}.collapsed-caption+.end-chevron{margin-left:0}.year-toggle:focus-visible,.year-tabs button:focus-visible{outline:2px solid #a06bc4;outline-offset:-3px}.empty-grades{padding:1rem;color:#977eaa}
@container admissions (max-width:1100px){.annual-heading{align-items:flex-start;flex-wrap:wrap}.annual-heading>div{width:100%}.year-tabs{margin-left:auto}.intro-grid{grid-template-columns:minmax(0,1.8fr) minmax(0,1fr)}.grades-hero h2{font-size:1.35rem}.grades-hero{padding:1.2rem 1rem;gap:.65rem}.future-plan h3{font-size:.9375rem}}
@media(max-width:600px){.intro-grid{grid-template-columns:minmax(0,1fr)}.grades-hero{padding:1.2rem 1rem}.grades-hero h2{font-size:1.3rem}.future-plan p{margin-top:.5rem}.future-plan strong{font-size:2.3rem}.annual-heading{margin-top:1.2rem}.annual-heading h3{font-size:1.05rem}.annual-heading p{width:100%;line-height:1.8}.year-tabs{width:100%;gap:.4rem;justify-content:space-between}.year-tabs button{flex:1;min-width:0;padding:.65rem .4rem;font-size:.875rem}.year-tabs button>span{display:block;font-size:.8125rem;margin-top:.15rem}.year-toggle{padding:.8rem .7rem;gap:.4rem}.year-toggle>strong{font-size:1.05rem}.collapsed-caption{display:none}.year-badge{font-size:.8125rem}.desktop-break{display:none}}
</style>

<style scoped>
.intro-grid.without-plan{grid-template-columns:minmax(0,1fr)}
.annual-scope + .annual-scope{border-top:1px solid #eee3f6}
.scope-heading{padding:.9rem 1.15rem 0;color:#61348a;font-size:.9375rem;font-weight:700}
.summary-scope{display:flex;align-items:center;flex-wrap:wrap;gap:.65rem;margin:1rem 0;color:#623d7c;font-size:.875rem}
.summary-scope select{max-width:100%;border:1px solid #dec9ef;border-radius:.5rem;background:white;padding:.45rem .65rem}
</style>
