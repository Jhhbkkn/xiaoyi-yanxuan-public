<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { BookOpen, ChartColumn, ClipboardList, Wallet } from '@lucide/vue'
import AdmissionsOverview from '@/components/AdmissionsOverview.vue'
import ScholarshipOverview from '@/components/ScholarshipOverview.vue'
import ProfessionalSubjectReference from '@/components/ProfessionalSubjectReference.vue'
import { getSchoolSupplement, type SchoolSupplement, type PreviewMajor, type PolicyAmount } from '@/api/preview'
const RECENT_ADMISSION_YEARS = new Set([2024, 2025, 2026])
const props = defineProps<{ school: string; college: string; major: PreviewMajor }>()
const data = ref<SchoolSupplement | null>(null)
const error = ref('')
const loading = ref(true)
const tab = ref('annual')
let request = 0
async function load() {
  const current = ++request
  loading.value = true; error.value = ''; data.value = null
  try { const result = await getSchoolSupplement(props.school, props.major.id); if (current === request) data.value = result }
  catch { if (current === request) error.value = '补充资料加载失败，请重试。' }
  finally { if (current === request) loading.value = false }
}
watch([() => props.school, () => props.major.id], () => {
  tab.value = 'annual'
  void load()
}, { immediate: true })
const rows = computed(() => (data.value?.annual ?? []).filter(row => RECENT_ADMISSION_YEARS.has(row.year)).sort((a,b) => b.year-a.year))
const rules = computed(() => data.value?.rules ?? [])
const policies = computed(() => data.value?.finance ?? [])
const years = computed(() => [...new Set(rows.value.map(r => r.year))].sort((a,b) => a-b))
const yearLabel = computed(() => {
  const first = years.value[0], last = years.value.at(-1)
  if (!first) return '暂无近三年资料'
  if (years.value.length > 1) {
    return `${last! - first + 1 === years.value.length ? `${first}—${last}` : years.value.join('、')} 年资料`
  }
  return `${first} 年资料`
})
function amountText(entry: PolicyAmount) {
  const value = entry.amount != null ? entry.amount.toLocaleString()
    : entry.amountMin != null && entry.amountMax != null
      ? `${entry.amountMin.toLocaleString()}–${entry.amountMax.toLocaleString()}` : null
  return value == null ? null : `${value} 元${entry.period ? ` / ${entry.period}` : ''}`
}
function list(items?: string[]) { return items?.join('、') }
function practiceLink(value?: string | null) { return value && /^https?:\/\//i.test(value) ? value : null }
const tabs = [ {key:'annual',label:'历年招生与成绩',icon:ChartColumn}, {key:'rules',label:'复试规则',icon:ClipboardList}, {key:'finance',label:'学费与奖助',icon:Wallet} ]
</script>
<template>
  <article class="supplement">
    <header class="supplement-heading">
      <div class="supplement-identity">
        <p class="eyebrow"><BookOpen :size="18" />专业资料</p>
        <h2>{{ major.name }}</h2>
        <p>{{ college }}<template v-if="major.code"> · {{ major.code }}</template></p>
      </div>
      <span v-if="yearLabel" class="source-badge">{{ yearLabel }}</span>
    </header>
    <p v-if="loading" class="caption" role="status">正在读取专业资料…</p>
    <div v-else-if="error" class="caption" role="alert">
      <p>{{ error }}</p><button type="button" class="retry" @click="load">重新加载</button>
    </div>
    <template v-else-if="data">
      <nav class="tabs" aria-label="专业资料分类">
        <button v-for="item in tabs" :key="item.key" type="button" :class="{active:tab===item.key}"
          :aria-pressed="tab===item.key" @click="tab=item.key">
          <component :is="item.icon" :size="18" />{{ item.label }}
        </button>
      </nav>
      <template v-if="tab==='annual'">
        <AdmissionsOverview :rows="rows" :major="major" :college="college" />
        <ProfessionalSubjectReference :major="major" />
      </template>
      <section v-else-if="tab==='rules'" aria-label="复试规则">
        <p v-if="!rules.length">详情请见学校官网</p>
        <section v-for="(rule,index) in rules" :key="index" class="rule-section">
          <div class="section-heading">
            <h3>{{ rule.year ? `${rule.year} 年复试规则` : '复试规则' }}</h3>
            <span v-if="rule.scopeRaw || rule.collegeRaw">{{ rule.scopeRaw || rule.collegeRaw }}</span>
          </div>
          <p v-if="rule.userReview?.issues?.length" class="caption">复试规则待核对</p>
          <p v-if="rule.population" class="scope">{{ rule.population }}</p>
          <div v-if="rule.initialWeight != null || rule.retestWeight != null || rule.retestPass != null || rule.retestPassRawPoints != null"
            class="score-grid rules-grid">
            <div v-if="rule.initialWeight != null" class="score-card"><span>初试占比</span><strong>{{ rule.initialWeight }}<small>%</small></strong></div>
            <div v-if="rule.retestWeight != null" class="score-card"><span>复试占比</span><strong>{{ rule.retestWeight }}<small>%</small></strong></div>
            <div v-if="rule.retestPass != null || rule.retestPassRawPoints != null" class="score-card">
              <span>复试及格线</span><strong>{{ rule.retestPass ?? rule.retestPassRawPoints }}<small>{{ rule.retestPass != null ? ' / 100' : ' 分' }}</small></strong>
            </div>
          </div>
          <section v-if="rule.form || rule.formula" class="panel">
            <h3>考核方式与计分</h3><p v-if="rule.form">{{ rule.form }}</p><p v-if="rule.formula" class="formula">{{ rule.formula }}</p>
          </section>
          <aside v-if="rule.elimination?.length || rule.thresholdDetails?.length" class="notice">
            <h4>及格与淘汰条件</h4>
            <ul><li v-for="item in new Set([...(rule.elimination ?? []), ...(rule.thresholdDetails ?? [])])" :key="item">{{ item }}</li></ul>
          </aside>
          <section v-if="rule.machine" class="panel">
            <h3>机试环境与准备</h3>
            <dl class="machine">
              <div v-if="rule.machine.system"><dt>系统</dt><dd>{{ rule.machine.system }}</dd></div>
              <div v-if="rule.machine.languages?.length"><dt>语言</dt><dd>{{ list(rule.machine.languages) }}</dd></div>
              <div v-if="rule.machine.ides?.length"><dt>IDE</dt><dd>{{ list(rule.machine.ides) }}</dd></div>
              <div v-if="rule.machine.compiler"><dt>编译器</dt><dd>{{ rule.machine.compiler }}</dd></div>
              <div v-if="rule.machine.editors?.length"><dt>编辑器</dt><dd>{{ list(rule.machine.editors) }}</dd></div>
              <div v-if="rule.machine.dictionary"><dt>词典</dt><dd>{{ rule.machine.dictionary }}</dd></div>
            </dl>
            <p v-if="rule.machine.note" class="caption raw">{{ rule.machine.note }}</p>
            <a v-if="practiceLink(rule.machine.practiceUrl)" :href="practiceLink(rule.machine.practiceUrl)!" target="_blank" rel="noopener noreferrer">手册列出的上机练习平台</a>
          </section>
          <details class="evidence"><summary>查看完整复试规则</summary><p class="raw">{{ rule.raw }}</p></details>
        </section>
      </section>
      <section v-else aria-label="学费与奖助">
        <p v-if="!policies.length">详情请见学校官网</p>
        <section v-for="policy in policies" :key="policy.key">
          <p v-if="policy.userReview?.issues?.length" class="caption">费用资料待核对</p>
          <ScholarshipOverview v-if="policy.scholarships.length" :finance="policy" :show-pku-summary="school === '北京大学'" />
          <section v-for="(table, tableIndex) in policy.visualTables" :key="tableIndex" class="panel">
            <h3>{{ table.name }}</h3>
            <div class="table-scroll">
              <table :aria-label="table.name">
                <thead><tr><th v-for="column in table.columns" :key="column" scope="col">{{ column }}</th></tr></thead>
                <tbody>
                  <tr v-for="(row, rowIndex) in table.rows" :key="rowIndex">
                    <td v-for="(value, columnIndex) in row" :key="columnIndex">{{ value ?? '—' }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
            <p v-if="table.notes" class="caption">{{ table.notes }}</p>
          </section>
          <div class="section-heading"><h3>学制与学费</h3></div>
          <section class="panel">
            <ul v-if="policy.durationOptions?.length" class="duration-list">
              <li v-for="(duration,index) in policy.durationOptions" :key="index">
                {{ duration.scopeRaw ? duration.scopeRaw + ' · ' : '' }}{{ duration.years ?? duration.yearsOptions.join(' 或 ') }} 年
              </li>
            </ul>
            <h3 v-else-if="policy.durationYears != null">学制 {{ policy.durationYears }} 年</h3>
            <div v-if="policy.tuition.length" class="tuition-grid">
              <article v-for="(fee,index) in policy.tuition" :key="index" class="fee">
                <p v-if="fee.scopeRaw">{{ fee.scopeRaw }}</p>
                <strong v-if="amountText(fee)">{{ amountText(fee) }}</strong>
                <ul v-else-if="fee.amountSchedule?.length">
                  <li v-for="(item,i) in fee.amountSchedule" :key="i">
                    <template v-if="item.studyYear">第 {{ item.studyYear }} 年 · </template>{{ amountText(item) }}
                  </li>
                </ul>
                <p v-else-if="fee.raw">{{ fee.raw }}</p>
                <p v-if="fee.status" class="caption">{{ fee.status }}</p>
              </article>
            </div>
            <p v-else class="caption">手册未列明学费。</p>
          </section>
          <details class="evidence"><summary>查看费用与资助详情</summary><p class="raw">{{ policy.raw }}</p></details>
        </section>
      </section>
    </template>
  </article>
</template>
<style scoped>
.plan-banner{display:flex;align-items:center;justify-content:space-between;gap:1rem;padding:1rem;border:1px solid #dec9ef;border-radius:.8rem;background:#f6effb;margin:1rem 0}.plan-banner h3{font-weight:700;color:#64358b}.plan-banner strong{font-size:2rem;color:#74439a;white-space:nowrap}.plan-banner small{font-size:.875rem;font-weight:500}.supplement{min-width:0;padding:1.5rem;background:#fff;border:1px solid #e9dff2;border-radius:1.2rem;color:#594568}.supplement-heading{display:flex;align-items:start;justify-content:space-between;gap:1rem}.eyebrow{display:flex;gap:.5rem;align-items:center;color:#8754ad;font-size:.875rem;font-weight:700}.supplement h2{font-size:1.4rem;font-weight:750;color:#50296d;margin:.5rem 0}.supplement-heading>div>p:last-child{font-size:.875rem;color:#786785}.source-badge{font-size:.8125rem;background:#f3eafa;color:#74409b;padding:.5rem .65rem;border-radius:.65rem;white-space:nowrap}.tabs{display:flex;gap:.4rem;padding:.35rem;background:#f6f1fa;border-radius:.8rem;margin:1.3rem 0}.tabs button{display:flex;align-items:center;justify-content:center;gap:.4rem;flex:1;font-size:.875rem;padding:.75rem .4rem;border-radius:.6rem;color:#776383}.tabs button.active{background:white;box-shadow:0 2px 8px #5c367415;color:#75409c;font-weight:700}.section-heading{display:flex;justify-content:space-between;align-items:center;gap:1rem;margin:1.25rem 0}.section-heading h3,.panel h3{font-size:1rem;font-weight:700;color:#50296d}.section-heading>span{font-size:.875rem;color:#7d6989}.years{display:flex;gap:.25rem;flex-wrap:wrap}.years button{padding:.4rem .65rem;border-radius:.5rem;font-size:.875rem;background:#f7f2fa}.years button.active{background:#8651ae;color:white}.scope{font-size:.875rem;color:#7d6989;line-height:1.7;margin:.75rem 0}.score-grid{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:.65rem;margin:1rem 0}.score-card{background:linear-gradient(125deg,#faf6fe,#f0e5f8);border:1px solid #eee3f6;border-radius:.8rem;padding:1rem .8rem;min-width:0}.score-card>span,.numbers span{font-size:.875rem;color:#7b6689;display:block}.score-card strong{font-size:1.85rem;color:#65318c;display:block;font-variant-numeric:tabular-nums;margin-top:.35rem}.score-card small{font-size:.875rem;font-weight:500}.panel{border:1px solid #ece4f1;border-radius:.85rem;padding:1.1rem;margin-top:1rem;min-width:0}.panel>p{line-height:1.8;margin-top:.6rem}.caption{color:#85728e;font-size:.875rem;line-height:1.8;margin-top:.5rem}.numbers{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:.8rem;margin:1rem 0}.numbers>div{min-width:0}.numbers strong{display:block;font-size:1.3rem;font-weight:700;overflow-wrap:anywhere;margin-top:.4rem;color:#65318c}.secondary{border-top:1px solid #eee5f5;padding-top:1rem}.notice{border-left:3px solid #b28bcf;background:#f8f3fc;border-radius:0 .65rem .65rem 0;padding:1rem;margin:1rem 0;font-size:.875rem;line-height:1.8;color:#71547f}.notice h4{font-weight:700;margin-bottom:.4rem}.notice ul{list-style:disc;padding-left:1.1rem}.notice li+li{margin-top:.35rem}.table-scroll{overflow-x:auto;margin-top:.8rem}table{width:100%;border-collapse:collapse;font-size:.875rem;white-space:nowrap;text-align:left}th,td{padding:.75rem .65rem;border-bottom:1px solid #eee5f4}thead th{background:#f7f2fb;font-weight:650;color:#765389}.selected{background:#fcf8ff}.evidence{border-top:1px solid #eee5f4;margin-top:1.2rem;padding-top:1rem;font-size:.875rem;color:#7c658b}.evidence p{margin-top:.7rem;line-height:1.8;overflow-wrap:anywhere}.raw{white-space:pre-wrap}.direction{display:block;font-size:.875rem;line-height:1.8}.direction select{display:block;width:100%;border:1px solid #dfcfe9;padding:.6rem;border-radius:.5rem;margin-top:.3rem;background:#fff;color:#65318c}.exam-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:.6rem;margin-top:.8rem}.exam-grid>div{background:#faf7fc;padding:.8rem;border-radius:.6rem;display:flex;gap:.6rem;font-size:.875rem}.exam-grid b{color:#8c56b0}.rules-grid{grid-template-columns:repeat(3,minmax(0,1fr))}.formula{background:#f8f3fc;padding:.7rem;border-radius:.5rem;font-size:.9375rem}.machine{font-size:.875rem;margin-top:.8rem}.machine>div{display:grid;grid-template-columns:5rem minmax(0,1fr);gap:.5rem;margin-top:.7rem;line-height:1.7}.machine dt{color:#927d9f}.machine dd{overflow-wrap:anywhere}.panel a{display:inline-block;margin-top:.8rem;color:#8751ac;text-decoration:underline}.tuition-grid{display:grid;grid-template-columns:1fr 1fr;gap:.75rem;margin-top:.8rem}.fee{padding:1rem;background:#f9f5fc;border-radius:.75rem;line-height:1.7;font-size:.875rem}.fee strong{display:block;color:#67358c;font-size:1.6rem;margin:.4rem 0}.fee small{font-size:.875rem;font-weight:500}.scholarships{display:grid;gap:.8rem;margin-top:1rem}.scholarships article{border-bottom:1px solid #eee5f4;padding-bottom:1rem;font-size:.875rem;line-height:1.8}.scholarships h4{font-weight:700}.scholarships strong{display:block;color:#754297;font-size:1.1rem;margin:.4rem 0}.coverage{display:inline-block;border-radius:.35rem;background:#f5effa;color:#80579c;padding:.15rem .5rem;margin-bottom:.4rem}.retry{padding:.5rem 1rem;border-radius:.5rem;background:#f2e7fa;margin-top:.6rem}button:focus-visible,summary:focus-visible,select:focus-visible{outline:2px solid #9969be;outline-offset:3px}@media(max-width:1100px){.score-grid{grid-template-columns:repeat(2,minmax(0,1fr))}.rules-grid{grid-template-columns:repeat(3,minmax(0,1fr))}.source-badge{white-space:normal}}@media(max-width:600px){.supplement{padding:1rem}.tabs{gap:0}.tabs button{font-size:.875rem;flex-direction:column}.section-heading{align-items:start;flex-direction:column;gap:.7rem}.numbers{grid-template-columns:1fr 1fr}.numbers>div:last-child{grid-column:1/-1}.tuition-grid,.exam-grid{grid-template-columns:1fr}.rules-grid .score-card{padding:.75rem .4rem}.rules-grid .score-card strong{font-size:1.5rem}.score-card>span{font-size:.875rem}.score-card strong{font-size:1.65rem}}
</style>

<style scoped>
.supplement-heading{align-items:center;gap:.75rem;flex-wrap:wrap}
.supplement-identity{display:flex;align-items:center;flex-wrap:wrap;gap:.55rem .9rem;min-width:0}
.supplement-identity .eyebrow{margin:0;padding:.35rem .55rem;background:#f8f1fc;border-radius:.5rem;font-size:.875rem;white-space:nowrap}
.supplement-identity h2{font-size:1.25rem;line-height:1.4;margin:0;white-space:nowrap}
.supplement-identity>p:last-child{margin:0;line-height:1.6}
.supplement-heading .source-badge{margin-left:auto;padding:.4rem .65rem}
@media(max-width:600px){.supplement-identity{gap:.45rem .65rem}.supplement-identity>p:last-child{flex-basis:100%}.supplement-heading .source-badge{margin-left:0;font-size:.8125rem}}
</style>
