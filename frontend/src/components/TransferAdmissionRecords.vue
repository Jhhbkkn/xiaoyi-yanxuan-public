<script setup lang="ts">
import { computed } from 'vue'
import type { TransferAdmission } from '@/api/preview'
import { groupSchoolTransfers } from '@/utils/schoolTransfers'
import TransferRecordCard from '@/components/TransferRecordCard.vue'
const props = defineProps<{ records: TransferAdmission[] }>()
const grouped = computed(() => groupSchoolTransfers(props.records))
</script>
<template>
  <section class="transfers" aria-label="全校调剂录取记录">
    <p v-if="!records.length" class="caption">暂无已收录的调剂录取信息。</p>
    <section v-for="year in grouped.years" :key="year.year ?? 'unknown'" class="transfer-year">
      <h3>{{ year.year ? `${year.year} 年` : '年份未注明' }}</h3>
      <section v-for="college in year.colleges" :key="college.name" class="transfer-college">
        <h4>{{ college.name }}</h4>
        <section v-for="major in college.majors" :key="major.key" class="transfer-major">
          <h5 v-if="major.name !== '调剂情况'">{{ major.name }}</h5>
          <TransferRecordCard v-for="row in major.records" :key="row.id" :row="row" />
        </section>
      </section>
    </section>
    <details v-if="grouped.unbound.length" class="unbound">
      <summary>其他调剂说明（{{ grouped.unbound.length }} 条）</summary>
      <article v-for="row in grouped.unbound" :key="row.id" class="record">
        <h4>{{ row.year ? `${row.year} 年` : '年份未注明' }}</h4><p class="raw">{{ row.raw }}</p>
      </article>
    </details>
  </section>
</template>
<style scoped>
.transfers{min-width:0;color:#5c3375}.transfers h3,.transfers h4,.transfers h5{font-weight:700}.transfer-year+.transfer-year{margin-top:1.5rem}.transfer-year>h3{font-size:1.15rem;color:#603080;padding-bottom:.6rem;border-bottom:1px solid #eadff3}.transfer-college{margin-top:1rem}.transfer-college>h4{font-size:1rem;color:#684382;margin-bottom:.6rem}.transfer-major{border:1px solid #eee3f6;border-radius:.8rem;padding:.9rem 1rem;margin-top:.6rem}.transfer-major>h5{font-size:.95rem;line-height:1.7}.raw{white-space:pre-wrap;overflow-wrap:anywhere;line-height:1.8;font-size:.875rem;margin:.6rem 0}.unbound summary{cursor:pointer;font-size:.875rem;color:#805199}.unbound{margin-top:1.5rem;border-top:1px solid #eadff3;padding-top:1rem}.unbound .record{padding:.7rem 0;border-bottom:1px solid #eee3f6}.caption{font-size:.875rem;color:#866b98;line-height:1.7;margin-top:.5rem}@media(max-width:600px){.transfer-major{padding:.8rem}}
</style>
