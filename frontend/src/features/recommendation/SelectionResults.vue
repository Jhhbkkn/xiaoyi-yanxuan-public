<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Bookmark, Heart, MessageCircle, Scale } from '@lucide/vue'
import type { SelectionPlan } from './plan'
import { englishAssessment, preparationAdvice } from './plan'
import { buildShortlist, shortlistTabs, referenceBands, referenceLimit, pendingLimit, type ShortlistTab } from './shortlist'
import AssessmentDetails from './AssessmentDetails.vue'
import SelectionEvidence from './SelectionEvidence.vue'
import { yearRange } from './evidence'
import { scoreTotal, targetTotal, preparedSubjectSummary } from './form'
import { chartScore, fieldFor, refKey, schoolLevels } from '@/features/comparison/data'
import { displayField } from '@/utils/admissionMetrics'
import { useComparisonStore } from '@/stores/comparison'
import { useFavoritesStore } from '@/stores/favorites'
import { useSelectionSchemesStore } from '@/stores/selectionSchemes'
const props = defineProps<{ plan: SelectionPlan }>()
const emit = defineEmits<{ ask: [question: string]; adjust: [] }>()
const comparison = useComparisonStore()
const schemes=useSelectionSchemesStore()
const favorites = useFavoritesStore()
const tab = ref<ShortlistTab>('综合候选')
const scope = ref<'all'|'preferred'|'additional'>('all')
const notice = ref('')
const scopedCandidates = computed(()=>props.plan.candidates.filter(candidate => {
  const preferred = candidate.preference?.primary ?? true
  return scope.value === 'all' || (scope.value === 'preferred' ? preferred : !preferred)
}))
const shortlist = computed(()=>buildShortlist(scopedCandidates.value))
const visible = computed(()=>shortlist.value[tab.value])
const onlyPending = computed(()=>shortlist.value.待评估.length > 0 && referenceBands.every(band=>!shortlist.value[band].length))
const pendingReasons = computed(()=>[...new Set(shortlist.value.待评估.flatMap(candidate=>candidate.assessment ? [candidate.assessment.reason] : []))])
const allScopes = computed(()=>buildShortlist(props.plan.candidates))
const preferredScope = computed(()=>buildShortlist(props.plan.candidates.filter(c=>c.preference?.primary ?? true)))
const additionalScope = computed(()=>buildShortlist(props.plan.candidates.filter(c=>c.preference?.primary === false)))
const availableYears = computed(()=>yearRange(visible.value.flatMap(c=>c.coverage?.recordedAdmissionYears || [])))
const overviewCount = computed(()=>allScopes.value.综合候选.length)
watch(()=>props.plan.id,()=>{tab.value='综合候选';scope.value='all';notice.value=''})
function add(index: number) {
  const c=visible.value[index]!
  notice.value=comparison.add(c.entry.ref) || `已加入 ${c.entry.school.name} · ${c.entry.major.id}，可前往院校对比。`
}
const savingPlan=ref(false)
async function save(){if(savingPlan.value)return;savingPlan.value=true;notice.value='正在保存方案…';try{const ok=await schemes.saveConfirmed(props.plan);notice.value=ok?(schemes.signedIn?'择校方案已保存到账号。':'已保存到当前浏览器。'):(schemes.error||schemes.notice||'尚未保存到账号，本机草稿已保留。')}finally{savingPlan.value=false}}

</script>
<template>
  <section class="selection-results" aria-label="择校候选方案">
    <div class="result-heading"><div><span>演示资料筛选 · 待核对</span><h2>你的择校候选方案</h2></div><button type="button" class="secondary-button" :disabled="savingPlan" @click="save"><Bookmark :size="16" />收藏方案</button></div>
    <div class="result-stats"><div><strong>{{ plan.searchedSchoolCount }}</strong><span>已检索院校</span></div><div><strong>{{ overviewCount }}</strong><span>综合短名单</span></div><div><strong>{{ availableYears }}</strong><span>当前名单录取资料年份</span></div></div>
    <p class="result-basis">结合意向和模考，从全国院校中筛出短名单。冲刺、稳妥、保底各最多 {{ referenceLimit }} 所，每档同一所学校只展示一个专业。</p>
    <p class="result-basis">{{ englishAssessment(plan.form) }}</p>
    <details class="result-summary"><summary>查看本次个人背景与考研目标</summary><p>{{ plan.form.school.join('、') }} · {{ plan.form.major }} · {{ plan.form.degree }} · {{ plan.form.graduation }} 年毕业</p><p>{{ plan.form.examYear }} 年 · {{ plan.form.applyType }} · {{ plan.form.studyMode }}</p><p>目标专业：{{ plan.form.targetMajor.join('、') }}；地区：{{ plan.form.targetRegion.join('、') }}；层次：{{ plan.form.tiers.join('、') }}</p><p>当前准备科目：{{ preparedSubjectSummary(plan.form) }}</p><p>科目偏好：{{ plan.form.examPreference }}；目标院校：{{ plan.form.targetSchool.join('、') || '不限' }}</p><p>目标总分：{{ targetTotal(plan.form) ?? '未完整填写' }}；模考总分：{{ scoreTotal(plan.form) ?? '未完整填写' }}（分别记录）</p></details>
    <details class="result-summary">
      <summary>参考分层怎么算</summary>
      <p>有至少两年复试线即可初筛。科目未核对的标为「分数初筛」，已有明确冲突的年份单独展示。</p>
      <p>冲刺参考表示分数仍有差距或余量较小。稳妥参考需达到已录入的分数要求，并在历史最高线之上预留 15 分，录取成绩有记录时还会一起对照。保底参考需覆盖更大的历史波动和录取成绩参考值；已知统考名额减少时，只列为稳妥参考。</p>
    </details>
    <label class="result-scope">意向范围 <select v-model="scope">
      <option value="all">全国短名单（{{ allScopes.综合候选.length }}）</option>
      <option value="preferred">优先候选（{{ preferredScope.综合候选.length }}）</option>
      <option value="additional">拓展备选（{{ additionalScope.综合候选.length }}）</option>
    </select></label>
    <div class="result-tabs" aria-label="候选方案梯度"><button v-for="item in shortlistTabs" :key="item" type="button" :aria-pressed="tab===item" :class="{selected:tab===item}" @click="tab=item">{{ item }}（{{ shortlist[item].length }}）</button></div>
    <p v-if="onlyPending && (tab === '综合候选' || tab === '待评估')" class="result-basis">
      下面列出优先核对的 {{ shortlist.待评估.length }} 所学校。{{ pendingReasons.join('') }}展开卡片可查看具体年份和分差。
    </p>
    <p v-if="notice" class="result-notice" role="status">{{ notice }} {{ comparison.storageNotice }}</p>
    <div v-if="!plan.candidates.length" class="result-empty"><h3>现有资料中没有满足这些条件的条目</h3><p>可以调整目标专业、报考类型、学习方式或科目要求后重新检索。</p><button type="button" class="secondary-button" @click="emit('adjust')">调整条件</button></div>
    <div v-else-if="!visible.length" class="result-empty"><h3>当前没有{{ tab }}条目</h3><p>可查看待评估短名单（最多 {{ pendingLimit }} 所）及各专业的逐年分差。</p><button type="button" class="secondary-button" @click="tab='综合候选';scope='all'">查看综合候选</button></div>
    <div v-else class="candidate-grid">
      <article v-for="(candidate,index) in visible" :key="refKey(candidate.entry.ref)" class="candidate-card"><h3>{{ candidate.entry.school.name }}</h3><p class="candidate-college">{{ candidate.entry.college.name }}{{ candidate.entry.college.campus ? ` · ${candidate.entry.college.campus}` : '' }}</p><p>{{ candidate.entry.major.name }} · {{ candidate.entry.major.id }}</p><span class="candidate-levels">{{ schoolLevels(candidate.entry.school) }} · {{ candidate.preference?.primary ?? true ? '优先候选' : '拓展备选' }}</span><dl><div><dt>{{ candidate.entry.ref.dataYear || '未标注' }} 年复试线</dt><dd>{{ chartScore(candidate.entry,'复试线') ?? '暂无可比值' }}</dd></div><div><dt>{{ candidate.entry.ref.planYear || '未标注' }} 年拟招生人数</dt><dd>{{ displayField(fieldFor(candidate.entry,'拟招生人数',true)) }}</dd></div><div><dt>专业课原文</dt><dd>{{ candidate.entry.major.subject || '未提供' }}</dd></div></dl><h4>为什么入选</h4><ul><li v-for="reason in candidate.reasons" :key="reason">{{ reason }}</li></ul><details><summary>风险与需核对事项（{{ candidate.risks.length }}）</summary><p v-for="risk in candidate.risks" :key="risk">{{ risk }}</p></details><AssessmentDetails :candidate="candidate" :form="plan.form" @ask="emit('ask',$event)" /><SelectionEvidence :candidate="candidate" :form="plan.form" /><div class="candidate-actions"><RouterLink :to="{name:'school-detail',params:{id:candidate.entry.school.name},query:{major:candidate.entry.major.id}}">院校详情</RouterLink><button type="button" @click="add(index)"><Scale :size="14" />加入对比</button><button type="button" :aria-pressed="favorites.majors.some(m=>m.school===candidate.entry.school.name&&m.id===candidate.entry.major.id)" @click="favorites.toggleMajor({school:candidate.entry.school.name,id:candidate.entry.major.id,name:candidate.entry.major.name})"><Heart :size="14" />收藏专业</button><button type="button" @click="emit('ask',`为什么 ${candidate.entry.school.name} 的 ${candidate.entry.major.id} 入选？有什么风险？`)"><MessageCircle :size="14" />向小怡追问</button></div></article>
    </div>
    <section class="result-advice"><h3>下一阶段备考建议</h3><p v-for="advice in preparationAdvice(plan.form)" :key="advice">{{ advice }}</p></section><div class="result-followup"><MessageCircle :size="28" /><div><h3>想深入了解这份方案？</h3><p>小怡会承接你的填写信息和当前方案，继续解释入选理由、差异与风险。</p><button class="primary-button" type="button" @click="emit('ask','这份方案的入选依据是什么？')">向小怡追问</button></div></div>
  </section>
</template>
<style scoped>
.result-scope{display:flex;align-items:center;gap:10px;margin-top:16px;font-size:14px}.result-scope select{border:1px solid #e9d8f2;border-radius:8px;padding:6px 10px;background:#fcf8ff;max-width:100%}
.selection-results{padding:24px 0;color:#69457e}.result-heading{display:flex;justify-content:space-between;gap:12px;align-items:center}.result-heading span{color:#a17ab8;font-size:13px}.result-heading h2{font-size:24px;font-weight:750;margin-top:5px;color:#542d6e}.result-stats{display:grid;grid-template-columns:repeat(3,1fr);gap:12px;margin:20px 0}.result-stats>div{display:grid;gap:5px;padding:17px;background:#f6edfc;border:1px solid #ecdcf6;border-radius:14px}.result-stats strong{font-size:24px;color:#9657b7}.result-stats span{font-size:13px;color:#9875ab}.result-basis,.result-summary{font-size:14px;line-height:1.9;color:#8c6a9f}.result-summary{padding:14px;background:#fcf8ff;border-radius:12px;margin-top:14px}.result-summary summary{cursor:pointer;font-weight:650;color:#805398}.result-summary p{margin-top:8px}.result-tabs{flex-wrap:wrap;display:flex;gap:6px;overflow:auto;margin:22px 0 16px;background:#faf5ff;padding:5px;border-radius:22px}.result-tabs button{flex:1;white-space:nowrap;padding:9px 12px;border-radius:20px;font-size:14px}.result-tabs .selected{background:#a264c5;color:white}.candidate-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:14px}.candidate-card{padding:18px;border:1px solid #e7d6f2;border-radius:16px;background:#fff}.candidate-card h3{font-size:21px;font-weight:750;color:#60367b}.candidate-card>p{font-size:14px;line-height:1.8;margin-top:6px}.candidate-college{color:#a484b6}.candidate-levels{display:inline-block;background:#f4e8fd;border-radius:7px;padding:3px 7px;color:#a571bf;font-size:12px;margin-top:8px}.candidate-card dl{display:grid;gap:7px;font-size:13px;margin:16px 0}.candidate-card dl>div{display:flex;justify-content:space-between;gap:12px}.candidate-card dd{font-weight:650;text-align:right}.candidate-card h4{font-weight:750;font-size:14px;margin-top:14px}.candidate-card ul{list-style:disc;padding-left:17px;font-size:13px;line-height:1.9;margin-top:6px}.candidate-card details{background:#fff8f0;border-radius:8px;padding:10px;font-size:13px;line-height:1.8;color:#9d7554;margin-top:14px}.candidate-card summary{cursor:pointer}.candidate-card details p{margin-top:8px}.candidate-actions{display:flex;flex-wrap:wrap;gap:12px;margin-top:16px;font-size:13px;color:#9a60b6}.candidate-actions button{display:flex;align-items:center;gap:4px}.candidate-actions button[aria-pressed=true]{color:#c85e9a}.result-empty{padding:35px 20px;text-align:center;display:grid;justify-items:center;gap:14px;background:#fcf9ff;border-radius:15px;color:#9473a6;font-size:14px;line-height:1.9}.result-empty h3{font-size:20px;font-weight:700;color:#70488a}.result-pagination{display:flex;align-items:center;justify-content:center;gap:20px;margin-top:20px;font-size:14px}.result-pagination button{padding:6px 12px;border:1px solid #e4cdef;border-radius:8px}.result-pagination button:disabled{opacity:.35}.result-advice{margin-top:24px;padding:20px;border-radius:14px;background:#f6effc;font-size:14px;line-height:1.9}.result-advice h3{font-weight:750;font-size:18px;color:#795094}.result-advice p{margin-top:8px}.result-followup{display:flex;gap:14px;margin-top:20px;padding:22px;border:1px solid #e0c6f0;border-radius:15px;background:linear-gradient(120deg,#fcf6ff,#f3e8fc);color:#9865b4}.result-followup>svg{flex:none}.result-followup h3{font-size:20px;font-weight:750;color:#74468e}.result-followup p{margin-top:7px;font-size:14px;line-height:1.8}.result-followup button{margin-top:14px}.result-notice{padding:12px;background:#f4e9fc;font-size:14px;line-height:1.7;margin-bottom:14px;border-radius:10px}
@media(max-width:1100px){.candidate-grid{grid-template-columns:1fr}}@media(max-width:560px){.result-heading{align-items:flex-start;flex-direction:column}.result-heading h2{font-size:22px}.result-stats{gap:6px}.result-stats>div{padding:12px 8px}.result-stats strong{font-size:21px}.result-stats span{font-size:12px}.result-tabs button{padding:8px 9px;font-size:13px}.result-followup{padding:16px}}
</style>
