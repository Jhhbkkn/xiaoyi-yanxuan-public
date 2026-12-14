<script setup lang="ts">
import { computed } from 'vue'
import { GraduationCap, Award, CalendarDays, Users, Target, Info, BookOpen, ClipboardList, ChevronDown } from '@lucide/vue'
import type { FinanceSupplement, PolicyAmount } from '@/api/preview'
import ScholarshipIllustration from '@/components/ScholarshipIllustration.vue'
const props=defineProps<{finance:FinanceSupplement; showPkuSummary?:boolean}>()
type AwardRecord=FinanceSupplement['scholarships'][number]
const groups=computed(()=>[
  {key:'national',title:'国家奖助项目',description:'由国家设立的研究生资助与奖励',icon:Award,items:props.finance.scholarships.filter(a=>a.name.includes('国家') && !a.name.includes('学业'))},
  {key:'academic',title:'研究生学业奖学金',description:'根据学业表现等综合评定的奖学金',icon:GraduationCap,items:props.finance.scholarships.filter(a=>a.name.includes('学业'))},
].filter(group=>group.items.length))
const primary=computed(()=>groups.value.flatMap(g=>g.items))
const otherAwards=computed(()=>props.finance.scholarships.filter(a=>!primary.value.includes(a)))
const typeCount=computed(()=>new Set(primary.value.map(a=>a.name.includes('助学金')?'助学资助':'奖学奖励')).size)
const firstCoverage=computed(()=>props.finance.scholarships.find(a=>a.name.includes('学业')&&a.name.includes('一档'))?.coverage)
function kind(award:AwardRecord){return award.name.includes('助学金')?'grant':award.name.includes('国家')?'trophy':/一档|一等/.test(award.name)?'gold':'silver'}
function category(award:AwardRecord) {
  if (award.name.includes('助学金')) return '助学资助'
  if (award.name.includes('国家')) return '荣誉奖励'
  return award.name.match(/([一二三四]档|[一二三四]等)/)?.[1] ?? '学业奖学金'
}
function monthly(award:AwardRecord){return award.conditions?.match(/每月发放\s*(\d+)\s*元/)?.[1]}
function amount(entry:PolicyAmount) {
  if (entry.amount != null) return entry.amount.toLocaleString()
  if (entry.amountMin != null && entry.amountMax != null) return `${entry.amountMin.toLocaleString()}–${entry.amountMax.toLocaleString()}`
  return null
}
function coverage(award:AwardRecord) {
  if (award.coverage == null) return '未列明'
  const sign = award.coverageKind === '上限' ? '≤ ' : award.coverageKind === '下限' ? '≥ ' : ''
  return `${sign}${award.coverage}%`
}
</script>
<template>
  <section class="scholarship-overview" aria-label="奖学金与助学金">
    <header class="scholarship-heading"><span class="heading-icon"><GraduationCap :size="27" /></span><h2>奖学金与助学金</h2><p>主要奖助项目与申请条件，以学校最新政策为准</p></header>
    <section v-for="group in groups" :key="group.key" class="award-group" :aria-label="group.title">
      <header><component :is="group.icon" :size="25" /><h3>{{ group.title }}</h3><span>{{ group.description }}</span></header>
      <div class="award-grid">
        <article v-for="(award,index) in group.items" :key="index" class="award-card" :data-award="kind(award)">
          <div class="award-main"><div class="award-art"><ScholarshipIllustration :kind="kind(award)" /></div><div class="award-body"><div class="award-title"><h4>{{ award.name }}</h4><span class="category" :class="kind(award)">{{ category(award) }}</span></div><p v-if="amount(award) || !award.amounts?.length" class="amount"><strong>{{ amount(award) ?? '未列明' }}</strong><span v-if="amount(award)"> 元<template v-if="award.period"> / {{ award.period }}</template></span></p>
          <ul v-else class="award-amounts"><li v-for="(item,i) in award.amounts" :key="i">{{ item.populationRaw ? item.populationRaw + ' · ' : '' }}{{ item.amountKind ? item.amountKind + ' ' : '' }}{{ amount(item) }} 元{{ item.period ? ' / ' + item.period : '' }}</li></ul><div class="award-meta"><span v-if="award.populationRaw"><Users :size="17" />{{ award.populationRaw }}</span><span v-if="monthly(award)"><CalendarDays :size="17" />发放方式：每月 {{ monthly(award) }} 元</span><span><component :is="group.key==='academic'?Target:Users" :size="17" />覆盖比例：{{ coverage(award) }}</span></div></div></div>
          <p v-if="award.conditions || award.raw" class="award-conditions"><component :is="group.key==='academic'?BookOpen:Info" :size="19" /><span>{{ award.conditions || award.raw }}</span></p>
        </article>
      </div>
    </section>
    <section v-if="showPkuSummary" class="policy-summary" aria-label="奖助政策说明"><h3><ClipboardList :size="27" />奖助政策说明</h3><div class="policy-stat"><strong>{{ primary.length }}<small> 项</small></strong><span>主要奖助项目</span></div><div class="policy-stat"><strong>{{ typeCount }}<small> 类</small></strong><span>助学资助与奖学奖励</span></div><div class="policy-stat"><strong>{{ firstCoverage==null?'—':`${firstCoverage}%` }}</strong><span>一档学业奖学金覆盖比例</span></div><p><Info :size="19" /><span>一档与二档学业奖学金属于同一体系，不重复累加。具体金额、评选条件及覆盖范围以学校最新政策为准。</span></p></section>
    <details v-if="otherAwards.length" class="other-awards"><summary><Award :size="18" /><span>其他奖助项目</span><ChevronDown :size="18" /></summary><article v-for="(award,index) in otherAwards" :key="index"><h4>{{ award.name }}</h4><p>{{ award.conditions || award.raw }}</p><span>金额：{{ amount(award) ? `${amount(award)} 元${award.period ? ' / '+award.period : ''}` : '未列明' }} · 覆盖比例：{{ coverage(award) }}</span></article></details>
  </section>
</template>
<style scoped>
.scholarship-overview{container-type:inline-size;container-name:scholarships;min-width:0;color:#5d3d75}.scholarship-heading{display:flex;align-items:center;gap:.75rem;flex-wrap:wrap;margin:.3rem 0 1rem}.heading-icon{display:grid;place-items:center;width:43px;height:43px;border-radius:.7rem;background:linear-gradient(135deg,#fcf6ff,#f0e1fc);color:#9b62c8}.scholarship-heading h2{font-size:1.45rem;font-weight:800;color:#39144f}.scholarship-heading p{font-size:.875rem;color:#826496}.award-group{padding:1.15rem;background:#fff;border:1px solid #f1e8f8;border-radius:1rem;box-shadow:0 4px 16px #74419305;margin-top:1rem}.award-group>header{display:flex;align-items:center;flex-wrap:wrap;gap:.6rem;margin-bottom:.85rem}.award-group>header>svg{color:#a369cd}.award-group h3{font-size:1.15rem;font-weight:800;color:#42175b}.award-group>header>span{border-left:1px solid #e0cdeb;padding-left:.65rem;color:#9376a3;font-size:.875rem}.award-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:1rem}.award-card{padding:1rem;border:1px solid #ead8f7;border-radius:.9rem;background:linear-gradient(125deg,#fff,#fefbff);min-width:0}.award-main{display:grid;grid-template-columns:85px minmax(0,1fr);gap:1rem;align-items:start}.award-art{aspect-ratio:1;border-radius:.8rem;background:linear-gradient(135deg,#faf5ff,#f1e6fc);padding:.1rem}.award-body{min-width:0}.award-title{display:flex;align-items:center;gap:.55rem;flex-wrap:wrap}.award-title h4{font-size:1.05rem;font-weight:750;color:#3e1755;line-height:1.5}.category{font-size:.8125rem;white-space:nowrap;padding:.3rem .55rem;border-radius:.6rem;background:#f5edfe;color:#8a54b6;line-height:1.35}.category.trophy{background:#fff4e0;color:#d89932}.category.gold{background:#e6f6ec;color:#38a56f}.category.silver{background:#f3e6fe;color:#a265cb}.amount{margin:.65rem 0 .75rem;line-height:1.3;color:#8032ac;display:flex;align-items:baseline;gap:.35rem;flex-wrap:wrap}.amount strong{font-size:2.25rem;font-weight:800;letter-spacing:-.025em;font-variant-numeric:tabular-nums}.amount>span{font-size:1rem;font-weight:650}.award-meta{display:flex;align-items:center;gap:.45rem;flex-wrap:wrap}.award-meta>span{display:flex;align-items:center;gap:.35rem;background:#f7f0fc;border-radius:.45rem;padding:.35rem .5rem;color:#8b57af;font-size:.875rem;line-height:1.5}.award-meta svg{flex-shrink:0;color:#9a62c4}.award-conditions{display:flex;align-items:flex-start;gap:.5rem;border-top:1px solid #eddef6;padding-top:.8rem;margin-top:1rem;font-size:.875rem;line-height:1.85;color:#886b9c}.award-conditions svg{flex-shrink:0;margin-top:.2rem;color:#9472af}.policy-summary{display:grid;grid-template-columns:minmax(0,1.25fr) minmax(0,.7fr) minmax(0,.9fr) minmax(0,1.15fr) minmax(0,2fr);align-items:center;gap:1rem;padding:1.25rem;border:1px solid #f1e7f8;border-radius:1rem;background:linear-gradient(115deg,#faf5ff,#f8f0fe);margin-top:1rem;min-width:0}.policy-summary h3{display:flex;align-items:center;gap:.6rem;color:#45165f;font-size:1.05rem;font-weight:750}.policy-summary h3 svg{flex-shrink:0;color:#9f65cd}.policy-stat{border-left:1px solid #e8d6f5;padding-left:1rem;min-width:0}.policy-stat strong{display:block;font-size:2rem;font-weight:800;color:#8b3ab2;line-height:1.2;white-space:nowrap}.policy-stat small{font-size:1rem;font-weight:650}.policy-stat>span{display:block;margin-top:.5rem;font-size:.875rem;line-height:1.6;color:#8a6d9d}.policy-summary>p{display:flex;align-items:flex-start;gap:.5rem;border-left:1px solid #e7d4f4;padding-left:1rem;font-size:.875rem;line-height:1.9;color:#8d6b9f}.policy-summary>p svg{flex-shrink:0;margin-top:.2rem}.other-awards{margin-top:.8rem;border:1px solid #ecdef6;border-radius:.7rem;background:#fdfaff;overflow:hidden}.other-awards summary{display:flex;align-items:center;gap:.5rem;padding:.8rem 1rem;color:#9162b0;cursor:pointer;font-size:.875rem;list-style:none}.other-awards summary::-webkit-details-marker{display:none}.other-awards summary>svg:last-child{margin-left:auto}.other-awards[open] summary>svg:last-child{transform:rotate(180deg)}.other-awards article{padding:.5rem 1rem 1rem;font-size:.875rem;line-height:1.8;color:#8c729c}.other-awards h4{font-weight:700;color:#5b3375}.other-awards article>span{display:block;margin-top:.4rem}summary:focus-visible{outline:2px solid #a475c5;outline-offset:-3px}
@container scholarships (max-width:1000px){.award-main{grid-template-columns:70px minmax(0,1fr);gap:.8rem}.amount strong{font-size:2rem}.award-title h4{font-size:1rem}.policy-summary{grid-template-columns:repeat(3,minmax(0,1fr))}.policy-summary h3{grid-column:1/-1}.policy-summary>p{grid-column:1/-1;border-left:0;border-top:1px solid #e7d4f4;padding:1rem 0 0}.policy-stat:nth-child(2){border-left:0;padding-left:0}}
@container scholarships (max-width:720px){.award-grid{grid-template-columns:minmax(0,1fr)}.award-main{grid-template-columns:85px minmax(0,1fr)}.award-group>header>span{width:100%;border-left:0;padding-left:0}.award-title h4{font-size:1.05rem}}
@media(max-width:600px){.scholarship-heading{gap:.55rem}.scholarship-heading h2{font-size:1.25rem}.scholarship-heading p{flex-basis:100%;line-height:1.8}.award-group{padding:.85rem}.award-main{grid-template-columns:62px minmax(0,1fr);gap:.7rem}.award-card{padding:.85rem}.award-title h4{font-size:.9375rem}.amount{gap:.2rem}.amount strong{font-size:1.8rem}.amount>span{font-size:.875rem}.award-meta>span{font-size:.8125rem}.policy-summary{padding:1rem;gap:.8rem}.policy-stat{padding-left:.6rem}.policy-stat strong{font-size:1.7rem}.policy-stat small{font-size:.875rem}.policy-stat>span{font-size:.8125rem}.category{font-size:.8125rem}.award-conditions{font-size:.875rem}}
</style>
