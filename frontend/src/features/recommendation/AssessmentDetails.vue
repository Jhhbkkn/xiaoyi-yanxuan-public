<script setup lang="ts">
import { ref } from 'vue'
import type { SelectionCandidate } from './plan'
import type { SelectionForm } from './form'
import { getAssessmentSummaries } from '@/api/modules/sourceEvidence'

const props = defineProps<{ candidate: SelectionCandidate; form: SelectionForm }>()
const emit = defineEmits<{ ask: [question: string] }>()
const saving = ref(false)
const error = ref('')
const signed = (value: number) => `${value > 0 ? '+' : ''}${value} 分`

async function confirm(year: number, selected: boolean) {
  if (saving.value) return
  const candidate = props.candidate
  const id = candidate.entry.major.id
  const next = new Set(candidate.confirmedYears ?? [])
  if (selected) next.add(year)
  else next.delete(year)
  const confirmed = [...next]
  saving.value = true
  error.value = ''
  try {
    const result = await getAssessmentSummaries([id], props.form, { [id]: confirmed })
    const updated = result.assessments[id]
    if (!updated) throw new Error('无评估结果')
    candidate.assessment = updated
    candidate.confirmedYears = updated.years.filter(row=>row.confirmedByUser).map(row=>row.year)
  } catch {
    if (candidate.assessment) candidate.assessment = { ...candidate.assessment }
    error.value = '更新评估失败，请重试。'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <section v-if="candidate.assessment" class="assessment">
    <div class="assessment-head"><b>{{ candidate.assessment.band }} · {{ candidate.assessment.evidenceLevel }}</b><span v-if="candidate.assessment.mockTotal !== null">模考 {{ candidate.assessment.mockTotal }} 分</span></div>
    <p>{{ candidate.assessment.reason }}</p>
    <p v-if="candidate.assessment.comparableYears">达到 {{ candidate.assessment.passedYears }} / {{ candidate.assessment.comparableYears }} 年已录入的分数要求，{{ candidate.assessment.verifiedSubjectYears }} 年已核对科目。</p>
    <details>
      <summary>逐年过线与录取分差</summary>
      <p v-if="!candidate.assessment.years.length">暂无可对照的历年记录。</p>
      <div v-for="year in candidate.assessment.years" :key="year.year" class="assessment-year">
        <b>{{ year.year }} 年</b>
        <p>复试总分线 {{ year.cutoff ?? '未收录或待核对' }}<span v-if="year.totalDifference !== null"> · 模考分差 {{ signed(year.totalDifference) }}</span></p>
        <p v-if="year.admissionMetric">{{ year.admissionMetric }} {{ year.admissionScore }} 分<span v-if="year.admissionDifference !== null"> · 模考分差 {{ signed(year.admissionDifference) }}</span></p>
        <p v-else>录取初试参考分未收录或待核对。</p>
        <p v-if="year.scopeNote">{{ year.scopeNote }}</p>
        <p v-if="year.passes !== null">{{ year.passes ? '达到已录入分数要求' : '未达到已录入分数要求' }}<span v-if="year.subjectShortfalls.length"> · {{ year.subjectShortfalls.join('、') }}</span></p>
        <label v-if="year.canConfirm" class="confirmation"><input :key="`${year.year}-${saving}`" type="checkbox" :checked="year.confirmedByUser" :disabled="saving" @change="confirm(year.year, ($event.target as HTMLInputElement).checked)" />我已核对当年目录，确认该条目初试科目、试卷范围和学习方式与本次选择一致</label>
      </div>
      <p v-if="saving" role="status">正在更新评估…</p><p v-if="error" role="alert">{{ error }}</p>
      <ul v-if="candidate.assessment.checks.length"><li v-for="check in candidate.assessment.checks" :key="check">{{ check }}</li></ul>
      <button type="button" class="assessment-ask" @click="emit('ask', `${candidate.entry.major.id} 的分层依据和逐年过线情况是什么？`)">向小怡追问分层依据</button>
    </details>
  </section>
</template>

<style scoped>
.assessment{background:#f7f0fb;border:1px solid #ead9f3;border-radius:12px;padding:12px;margin:12px 0;line-height:1.65;font-size:13px;color:#714d88;overflow-wrap:anywhere}
.assessment-head{display:flex;justify-content:space-between;gap:10px;margin-bottom:4px}.assessment-head b,.assessment summary{color:#713b94;font-weight:700}.assessment details{margin-top:6px}.assessment summary{cursor:pointer}.assessment-year{padding:8px 0;border-top:1px solid #ead9f3;margin-top:6px}.confirmation{display:flex;align-items:flex-start;gap:6px;margin-top:5px}.confirmation input{margin-top:4px;accent-color:#9657b7}.assessment ul{list-style:disc;padding-left:1.2em;margin-top:8px}.assessment-ask{color:#713b94;margin-top:6px;text-decoration:underline}
</style>
