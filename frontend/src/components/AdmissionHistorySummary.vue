<script setup lang="ts">
import { computed } from 'vue'
import { TrendingUp, ChartColumn, Sparkles } from '@lucide/vue'
import type { AnnualSupplement } from '@/api/preview'
import { admissionRate, annualAdmissionSummary } from '@/utils/admissionMetrics'
const props=defineProps<{rows:AnnualSupplement[]}>()
const chronological=computed(()=>[...props.rows].sort((a,b)=>a.year-b.year))
const rate=(r:AnnualSupplement)=>admissionRate({raw:r.entrantsRaw ?? null,shared:r.sharedFieldRefs?.entrantsRaw ?? null},{raw:r.admittedRaw ?? null,shared:r.sharedFieldRefs?.admittedRaw ?? null})
const numericCount=(raw?: string | null)=>/^\d+$/.test(raw ?? '')?Number(raw):null
const chart=computed(()=>{
  const rows=chronological.value
  const values=rows.map(r=>r.cutoff).filter((v):v is number=>v!=null)
  const low=Math.floor((Math.min(...values, ...(values.length ? [] : [0]))-5)/5)*5
  const step=Math.max(5,Math.ceil((Math.max(0,...values)+5-low)/15)*5)
  const high=low+step*3
  const points=rows.flatMap((r,i)=>r.cutoff != null ? [({year:r.year,value:r.cutoff!,x:55+i*(220/Math.max(1,rows.length-1)),y:145-(r.cutoff-low)/(high-low)*110})] : [])
  return {points,ticks:Array.from({length:4},(_,i)=>({y:35+i*110/3,value:high-step*i})),path:points.map(p=>`${p.x},${p.y}`).join(' ')}
})
const counts=computed(()=>{
  const values=chronological.value.flatMap(r=>[numericCount(r.entrantsRaw),numericCount(r.admittedRaw)]).filter((v):v is number=>v!=null)
  const maximum=Math.max(5,...values)
  const ceiling=Math.max(15,Math.ceil(maximum/15)*15)
  return {ceiling,groups:chronological.value.map((r,i)=>({year:r.year,x:65+i*90,entrants:numericCount(r.entrantsRaw),admitted:numericCount(r.admittedRaw)})),ticks:Array.from({length:4},(_,i)=>({y:145-i*110/3,value:Math.round(ceiling*i/3)}))}
})
const observations=computed(()=>{
  const rows=chronological.value
  if(rows.length<2)return []
  const latest=rows.at(-1)!,previous=rows.at(-2)!
  const delta=latest.cutoff!=null&&previous.cutoff!=null?latest.cutoff-previous.cutoff:null
  const change=delta===null?'':delta===0?'，与上年持平':`，较上年${delta>0?'上升':'下降'} ${Math.abs(delta)} 分`
  return [
    {title:'复试线',text:`${rows.map(r=>r.year).join('、')} 年分别为 ${rows.map(r=>r.cutoff??'—').join(' → ')} 分${change}。`},
    {title:'录取人数',text:`各年统考实际录取为 ${rows.map(r=>annualAdmissionSummary(r).total ?? '—').join(' → ')}；录取表人数为 ${rows.map(r=>`${r.admittedRaw ?? '—'}（${annualAdmissionSummary(r).scope}）`).join(' → ')}。`},
    {title:'录取均分',text:`${rows.map(r=>r.admittedMean ?? '—').join(' → ')} 分，按对应年份展示。`},
  ]
})
</script>
<template>
  <section class="history-summary" aria-label="近三年数据总结">
    <header><TrendingUp :size="21" /><h3>{{ rows.length===3?'近三年数据总结':'已收录数据总结' }}</h3><p v-if="rows.length===3">2024—2026 年招生与录取数据</p></header>
    <div class="summary-grid" :class="{'single-year':rows.length<2}">
      <div class="summary-table"><div class="table-scroll" tabindex="0" aria-label="招生与录取汇总表"><table><thead><tr><th>年份</th><th>统考实际录取</th><th>一志愿录取</th><th>调剂录取</th><th>录取统计范围</th><th>复试线</th><th>录取最高分</th><th>录取最低分</th><th>录取平均分</th><th>复试人数</th><th>录取人数</th><th>录取率</th></tr></thead><tbody><tr v-for="r in rows" :key="r.year"><th>{{ r.year }}</th><td>{{ annualAdmissionSummary(r).total ?? '—' }}<small v-if="annualAdmissionSummary(r).breakdown">（{{ annualAdmissionSummary(r).breakdown }}）</small></td><td>{{ annualAdmissionSummary(r).firstChoice ?? '—' }}</td><td>{{ annualAdmissionSummary(r).transfer ?? '—' }}</td><td>{{ annualAdmissionSummary(r).scope }}</td><td>{{ r.cutoff??'—' }}</td><td>{{ r.admittedMax ?? '—' }}</td><td>{{ r.admittedMin ?? '—' }}</td><td>{{ r.admittedMean ?? '—' }}</td><td>{{ r.entrantsRaw ?? '—' }}</td><td>{{ r.admittedRaw ?? '—' }}</td><td><span class="rate-tag">{{ rate(r)===null?'—':`${rate(r)}%` }}</span></td></tr></tbody></table></div></div>
      <template v-if="rows.length>1">
        <section v-if="chart.points.length" class="mini-chart" aria-label="复试分数线趋势"><h4><TrendingUp :size="17" />复试分数线趋势</h4><svg viewBox="0 0 320 190" role="img" :aria-label="chart.points.map(point=>`${point.year}年${point.value}分`).join('，')"><g v-for="tick in chart.ticks" :key="tick.y"><line x1="45" :y1="tick.y" x2="290" :y2="tick.y" stroke="#f0e6f7" /><text x="34" :y="tick.y+4" text-anchor="end" fill="#947ba6" font-size="12">{{ tick.value }}</text></g><polygon :points="`${chart.points[0]?.x},145 ${chart.path} ${chart.points.at(-1)?.x},145`" fill="#eee0fa" opacity=".65" /><polyline :points="chart.path" fill="none" stroke="#a56bce" stroke-width="3" stroke-linejoin="round"/><g v-for="point in chart.points" :key="point.year"><circle :cx="point.x" :cy="point.y" r="4.5" fill="white" stroke="#9654c4" stroke-width="2.5"/><text :x="point.x" :y="point.y-12" text-anchor="middle" fill="#612d83" font-size="13" font-weight="700">{{ point.value }}</text><text :x="point.x" y="174" text-anchor="middle" fill="#7b5a91" font-size="13">{{ point.year }}</text></g></svg></section>
        <section v-if="counts.groups.some(group => group.entrants != null || group.admitted != null)" class="mini-chart" aria-label="录取表人数趋势"><h4><ChartColumn :size="17" />录取表人数趋势</h4><p class="chart-scope">{{ chronological.map(r => `${r.year}：${annualAdmissionSummary(r).scope}`).join('；') }}</p><div class="legend"><span>复试人数</span><span>录取人数</span></div><svg viewBox="0 0 320 190" role="img" :aria-label="`录取表人数；${chronological.map(r => `${r.year}年${annualAdmissionSummary(r).scope}`).join('，')}；含附加说明的数值不绘图`"><g v-for="tick in counts.ticks" :key="tick.y"><line x1="35" :y1="tick.y" x2="290" :y2="tick.y" stroke="#f0e6f7"/><text x="26" :y="tick.y+4" text-anchor="end" fill="#947ba6" font-size="12">{{ tick.value }}</text></g><g v-for="group in counts.groups" :key="group.year"><rect v-if="group.entrants!==null" :x="group.x-25" :y="145-group.entrants/counts.ceiling*110" width="24" :height="group.entrants/counts.ceiling*110" rx="4" fill="#ddc1f2"/><rect v-if="group.admitted!==null" :x="group.x+3" :y="145-group.admitted/counts.ceiling*110" width="24" :height="group.admitted/counts.ceiling*110" rx="4" fill="#ad77d1"/><text :x="group.x-13" :y="group.entrants===null?137:137-group.entrants/counts.ceiling*110" text-anchor="middle" fill="#744394" font-size="12">{{ group.entrants??'—' }}</text><text :x="group.x+15" :y="group.admitted===null?137:137-group.admitted/counts.ceiling*110" text-anchor="middle" fill="#744394" font-size="12">{{ group.admitted??'—' }}</text><text :x="group.x" y="174" text-anchor="middle" fill="#7b5a91" font-size="13">{{ group.year }}</text></g></svg></section>
        <section class="trend-notes"><h4><Sparkles :size="18" />三年数据解读</h4><ul><li v-for="note in observations" :key="note.title"><strong>{{ note.title }}：</strong>{{ note.text }}</li></ul></section>
      </template>
    </div>
  </section>
</template>
<style scoped>
.history-summary{background:#fff;border:1px solid #f1e7f8;border-radius:1rem;padding:1.15rem;margin-top:1.2rem;box-shadow:0 4px 18px #743d9d05;color:#5c3375;min-width:0}.history-summary>header{display:flex;align-items:center;gap:.65rem;flex-wrap:wrap;margin-bottom:.9rem}.history-summary>header>svg{color:#a169ce}.history-summary h3{font-size:1.05rem;font-weight:750;color:#441761}.history-summary>header p{font-size:.875rem;color:#8e739f;margin-left:.4rem}.summary-grid{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:.75rem}.summary-grid>div,.summary-grid>section{min-width:0;padding:.9rem;border:1px solid #f7f1fb;border-radius:.8rem;box-shadow:0 3px 10px #71409604}.summary-table{grid-column:1/-1}.table-scroll{overflow-x:auto}table{width:100%;border-collapse:collapse;font-size:.875rem;text-align:center;white-space:nowrap}th,td{padding:.7rem .45rem}thead th{font-weight:650;color:#684481;font-size:.875rem}tbody tr:first-child{background:#f7effd}tbody tr:first-child th{border-radius:.5rem 0 0 .5rem}tbody tr:first-child td:last-child{border-radius:0 .5rem .5rem 0}tbody th{font-weight:750}.rate-tag{display:inline-block;background:#f3e9fb;color:#9151ba;border-radius:.3rem;padding:.15rem .35rem;font-weight:650}.mini-chart h4,.trend-notes h4{display:flex;align-items:center;gap:.4rem;color:#50216d;font-size:.875rem;font-weight:700}.mini-chart h4 svg,.trend-notes h4 svg{color:#a668d1}.mini-chart>svg{width:100%;display:block;margin-top:.4rem}.legend{display:flex;justify-content:flex-end;gap:.6rem;font-size:.8125rem;color:#9275a5;margin-top:.4rem}.legend span:before{content:'';display:inline-block;width:9px;height:9px;border-radius:2px;margin-right:.3rem;background:#ddc1f2}.legend span:last-child:before{background:#ad77d1}.mini-chart:has(.legend)>svg{margin-top:-1rem}.trend-notes{background:linear-gradient(130deg,#fcf9ff,#f8f0fe)}.trend-notes h4{color:#9a5ec4}.trend-notes ul{padding-left:1rem;list-style:disc;font-size:.875rem;line-height:1.85;margin-top:.65rem}.trend-notes li+li{margin-top:.55rem}.single-year{grid-template-columns:minmax(0,1fr)}
@container admissions (min-width:1250px){.summary-grid{grid-template-columns:minmax(0,1.8fr) minmax(0,1fr) minmax(0,1fr) minmax(0,1.3fr)}.summary-table{grid-column:auto}}
@container admissions (max-width:850px){.summary-grid{grid-template-columns:repeat(2,minmax(0,1fr))}.trend-notes{grid-column:1/-1}}
@media(max-width:600px){.history-summary{padding:1rem .75rem}.summary-grid{grid-template-columns:minmax(0,1fr)}.summary-grid>div,.summary-grid>section{padding:.75rem}.history-summary>header p{margin-left:0}.summary-table{grid-column:auto}.mini-chart>svg{max-height:220px}.trend-notes{grid-column:auto}}
</style>

<style scoped>
.chart-scope{font-size:.8125rem;color:#866b98;line-height:1.6;margin-top:.4rem}.summary-table small{display:block;font-size:.8125rem;color:#866b98}
</style>
