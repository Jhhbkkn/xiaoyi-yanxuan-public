<script setup lang="ts">
import { computed } from 'vue'
import { transferScoreRange, type TransferDisplayRecord } from '@/utils/transferEvidence'
const props = defineProps<{ row: TransferDisplayRecord }>()
const range = computed(() => transferScoreRange(props.row))
const hasMetrics = computed(() => [props.row.admittedRaw, props.row.quotaRaw, props.row.admittedMax, props.row.admittedMin, props.row.admittedMean].some(value => value != null))
</script>
<template>
  <article class="record">
    <span v-if="row.batchRaw" class="batch">{{ row.batchRaw }}</span>
    <div v-if="row.transferState === 'none'"><p class="no-transfer">{{ row.statusNote ? '原文标注：无调剂' : '无调剂' }}</p>
    <p v-if="row.statusNote" class="source">{{ row.statusNote }}</p></div>
    <template v-else>
      <dl v-if="hasMetrics">
        <div v-if="row.quotaRaw != null"><dt>调剂名额</dt><dd>{{ row.quotaRaw }}<small> 个</small></dd></div>
        <div v-if="row.admittedRaw != null || row.quotaRaw == null"><dt>调剂录取人数</dt><dd>{{ row.admittedRaw ?? '—' }}<small v-if="row.admittedRaw != null"> 人</small></dd></div>
        <div><dt>最高分</dt><dd>{{ row.admittedMax ?? '—' }}</dd></div>
        <div><dt>最低分</dt><dd>{{ row.admittedMin ?? '—' }}</dd></div>
        <div><dt>平均分</dt><dd>{{ row.admittedMean ?? '—' }}</dd></div>
      </dl>
      <figure v-if="range" class="score-range" aria-label="调剂录取分数区间">
        <figcaption>录取分数区间</figcaption>
        <svg viewBox="0 0 400 95" role="img" :aria-label="`最低分${range.min}，${range.mean == null ? '' : `平均分${range.mean}，`}最高分${range.max}`">
          <line x1="35" y1="40" x2="365" y2="40" stroke="#eadff3" stroke-width="7" stroke-linecap="round" />
          <line :x1="range.minX" y1="40" :x2="range.maxX" y2="40" stroke="#b185d2" stroke-width="7" stroke-linecap="round" />
          <circle :cx="range.minX" cy="40" r="4" fill="#8f54b8" /><circle :cx="range.maxX" cy="40" r="4" fill="#8f54b8" />
          <g v-if="range.meanX != null"><circle :cx="range.meanX" cy="40" r="6" fill="white" stroke="#723c9d" stroke-width="2.5" /><text :x="range.meanX" y="20" text-anchor="middle" fill="#723c9d" font-size="12">均分 {{ range.mean }}</text></g>
          <g fill="#947ba5" font-size="12"><text x="35" y="68" text-anchor="middle">{{ range.low }}</text><text x="365" y="68" text-anchor="middle">{{ range.high }}</text></g>
        </svg>
        <p>最低 {{ range.min }}<span v-if="range.mean != null"> · 平均 {{ range.mean }}</span> · 最高 {{ range.max }}</p>
      </figure>
    </template>
  </article>
</template>
<style scoped>
.record{padding:.7rem 0;border-bottom:1px solid #eee3f6}.record:last-child{border-bottom:0;padding-bottom:0}.record dl{display:grid;grid-template-columns:repeat(auto-fit,minmax(115px,1fr));gap:.6rem}.record dl>div{background:#faf5fd;padding:.75rem;border-radius:.6rem}.record dt,.source{font-size:.875rem;color:#866b98;line-height:1.7}.record dd{font-size:1.4rem;color:#68328c;font-weight:750;margin-top:.25rem;overflow-wrap:anywhere}.record dd small{font-size:.8rem;font-weight:400}.source{font-size:.8125rem}.no-transfer,.batch{display:inline-block;border-radius:.4rem;background:#f1edf6;color:#7f6891;padding:.3rem .65rem;font-size:.875rem}.no-transfer{margin:.2rem 0}.batch{margin-bottom:.6rem;background:#f4e8fb;color:#8752a6}.score-range{margin:.8rem 0 .2rem;border:1px solid #f0e6f6;border-radius:.6rem;padding:.7rem 1rem}.score-range figcaption{font-size:.8125rem;color:#866b98}.score-range svg{display:block;width:100%;max-height:100px}.score-range p{font-size:.8125rem;color:#866b98;text-align:center;line-height:1.6;margin-top:-.7rem}@media(max-width:600px){.record dl{grid-template-columns:repeat(2,minmax(0,1fr))}.score-range{padding:.6rem .5rem}}
</style>
