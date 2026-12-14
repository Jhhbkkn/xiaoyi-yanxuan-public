<script setup lang="ts">
import { ref } from 'vue'
import { getEntryEvidence } from '@/api/modules/sourceEvidence'
import type { SelectionCandidate } from './plan'
import type { SelectionForm } from './form'
import { yearRange } from './evidence'
import { displayField } from '@/utils/admissionMetrics'
import AnnualAdmissionPanel from '@/components/AnnualAdmissionPanel.vue'
const props = defineProps<{candidate: SelectionCandidate; form: SelectionForm}>()
const loading = ref(false)
const error = ref('')
async function load() {
  const candidate = props.candidate
  if (candidate.evidence || loading.value) return
  loading.value = true
  error.value = ''
  try {
    const context = await getEntryEvidence([candidate.entry.major.id], props.form)
    const entry = context.entries[0]
    if (!entry?.history.supplement || entry.identity.recordId !== candidate.entry.major.id) throw new Error('资料身份不一致')
    candidate.evidence = entry
    candidate.schoolMaterials = context.schoolMaterials[entry.identity.school]
  } catch {
    error.value = '历年资料加载失败，请重试。'
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <section v-if="candidate.coverage" class="selection-evidence">
    <p><b>录取资料：</b>{{ yearRange(candidate.coverage.recordedAdmissionYears) }}<br /><b>计划资料：</b>{{ yearRange(candidate.coverage.recordedPlanYears) }}</p>
    <p v-if="candidate.coverage.missingAdmissionYears.length" class="missing">缺失录取年度：{{ candidate.coverage.missingAdmissionYears.join('、') }}（未收录）</p>
    <details @toggle="($event.target as HTMLDetailsElement).open && load()">
      <summary>查看全部历年资料与缺失项</summary>
      <p v-if="loading" role="status">正在读取历年资料…</p>
      <p v-if="error" role="alert">{{ error }} <button type="button" @click="load">重试</button></p>
      <template v-if="candidate.evidence">
      <p class="scope">以下保留各年、各方向及来源口径。基础记录与补充资料如有差异，请对照原文核对。</p>
      <section v-for="year in candidate.evidence.history.expectedAdmissionYears" :key="year" class="evidence-year">
        <h4>{{ year }} 年{{ candidate.evidence.history.missingAdmissionYears.includes(year) ? ' · 未收录' : '' }}</h4>
        <p v-if="candidate.evidence.history.missingFieldsByYear[year]?.length" class="missing">缺失字段：{{ candidate.evidence.history.missingFieldsByYear[year]!.join('、') }}</p>
        <dl v-for="block in candidate.evidence.history.admissionYears.filter(b=>b.year===year)" :key="block.year">
          <template v-for="(value,label) in block.metrics" :key="label"><dt>{{ label }}（基础记录）</dt><dd>{{ value.raw ?? '未收录' }}<small v-if="value.sharedScope"> · {{ value.sharedScope }}</small><small v-if="value.status"> · {{ value.status }}</small></dd></template>
        </dl>
        <div v-for="(row,index) in candidate.evidence.history.supplement.annual.filter(r=>r.year===year)" :key="index" class="annual-source">
          <p><b>{{ row.directionRaw || row.direction || '专业汇总' }}</b>{{ row.population ? ` · ${row.population}` : '' }}</p>
          <AnnualAdmissionPanel :row="row" />
        </div>
      </section>
      <details><summary>全部基础字段与招生计划原文</summary><dl><template v-for="(field,label) in candidate.evidence.history.recordedFields" :key="label"><dt>{{ label }}</dt><dd>{{ displayField(field) }}<small v-if="field.status"> · {{ field.status }}</small></dd></template></dl></details>
      <details><summary>复试规则（{{ candidate.evidence.history.supplement.rules.length }} 条）</summary><p v-if="!candidate.evidence.history.supplement.rules.length">详情请见学校官网</p><article v-for="(rule,index) in candidate.evidence.history.supplement.rules" :key="index"><h4>{{ rule.year || '未标注年份' }} · {{ rule.college || rule.scopeRaw || '适用范围需核对' }}</h4><p>{{ rule.raw }}</p><small>来源：{{ rule.source?.title }}；{{ rule.source?.verification }}</small></article></details>
      <details><summary>费用与资助（{{ candidate.evidence.history.supplement.finance.length }} 条）</summary><p v-if="!candidate.evidence.history.supplement.finance.length">详情请见学校官网</p><article v-for="(policy,index) in candidate.evidence.history.supplement.finance" :key="index"><h4>{{ policy.year || '未标注年份' }} · {{ policy.applicability || '适用范围需核对' }}</h4><p>{{ policy.raw }}</p><small>来源：{{ policy.source?.title }}；{{ policy.source?.verification }}</small></article></details>
      <details v-if="candidate.schoolMaterials?.sourceEvidence?.pages"><summary>学校原文与范围说明</summary><p class="scope">{{ candidate.schoolMaterials.scopeNotice }}</p><article v-for="(raw,page) in candidate.schoolMaterials.sourceEvidence.pages" :key="page"><h4>资料第 {{ page }} 页</h4><p>{{ raw }}</p></article></details>
      </template>
    </details>
  </section>
</template>

<style scoped>
.selection-evidence{border-top:1px solid #eadcf3;margin-top:14px;padding-top:12px;font-size:13px;line-height:1.8;color:#805d97;min-width:0}.selection-evidence p{white-space:pre-wrap;overflow-wrap:anywhere}.selection-evidence details{margin-top:10px}.selection-evidence summary{cursor:pointer;color:#744296;font-weight:650}.selection-evidence .missing{color:#91633e;background:#fff7eb;padding:6px 9px;border-radius:6px;margin-top:6px}.evidence-year{margin:12px 0;border-top:1px solid #eee3f5;padding-top:10px}.selection-evidence h4{font-weight:700;color:#673c82}.selection-evidence dl{display:grid;grid-template-columns:minmax(0,1fr) minmax(0,1fr);gap:5px 10px;margin-top:8px}.selection-evidence dd{overflow-wrap:anywhere}.selection-evidence small,.selection-evidence .scope{color:#9982a7}.annual-source,.selection-evidence article{margin-top:10px}
</style>
