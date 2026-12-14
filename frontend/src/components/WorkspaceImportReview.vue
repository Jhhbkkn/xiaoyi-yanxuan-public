<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useComparisonStore } from '@/stores/comparison'
const comparison=useComparisonStore(),confirmed=ref(false),busy=ref(false)
const blocked=computed(()=>comparison.importReview?.results.some(item=>!['READY','IDENTICAL','DATA_CHANGED'].includes(item.status)))
watch(()=>comparison.importReview,()=>{confirmed.value=false})
async function submit(){if(!confirmed.value||busy.value||blocked.value)return;busy.value=true;try{await comparison.confirmHistoricalImport()}finally{busy.value=false}}
</script>
<template>
<section v-if="comparison.importReview" class="import-review" aria-label="历史对比方案导入核对">
  <h2>历史方案资料需要核对</h2><p>原方案和备份仍在本机。原样导入会保留原年份，并标为待处理；未确认更新的条目不用于分析。</p>
  <article v-for="(item,index) in comparison.importReview.results" :key="index"><strong>{{ item.clientKey || '当前对比' }}</strong><p>{{ item.message }}</p><div v-for="entry in item.differences" :key="entry.position"><p>{{ entry.original?.school }} · {{ entry.original?.college }} · {{ entry.original?.majorId }}</p><p v-for="difference in entry.differences" :key="difference.field">{{ ({dataYear:'录取年份',planYear:'计划年份',campus:'校区',school:'院校',college:'学院',majorId:'专业记录'} as Record<string,string>)[difference.field] || difference.field }}：原值 {{ difference.submitted ?? '未记录' }}，当前 {{ difference.current ?? '未记录' }}</p></div></article>
  <p v-if="blocked">请先在当前对比或“我的对比方案”中处理内容冲突；达到上限或记录失效的项目需单独处理，原稿会继续保留。</p>
  <label v-if="!blocked"><input v-model="confirmed" type="checkbox" />我已查看差异，确认保留原值作为历史方案导入</label>
  <button :disabled="!confirmed || busy || blocked" @click="submit">{{ busy ? '正在导入并核对…' : '原样导入历史方案' }}</button>
  <p v-if="comparison.migrationNotice" role="status">{{ comparison.migrationNotice }}</p>
</section>
</template>
<style scoped>
.import-review{border:1px solid #d7bfe8;border-radius:16px;background:white;padding:22px;margin:20px 0;color:#603e7a;font-size:1rem;line-height:1.8}.import-review h2{font-size:1.2rem;font-weight:700}.import-review article{padding:14px 0;border-bottom:1px solid #eee3f5;overflow-wrap:anywhere}.import-review label{display:flex;gap:10px;margin:16px 0;align-items:start}.import-review input{margin-top:7px}.import-review button{padding:10px 16px;border-radius:10px;background:#8851b6;color:white}.import-review button:disabled{opacity:.5}
</style>
